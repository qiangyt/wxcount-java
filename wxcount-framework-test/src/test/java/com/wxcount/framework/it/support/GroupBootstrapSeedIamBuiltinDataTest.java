/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.it.support;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("GroupBootstrap.seedIamBuiltinData - mock JDBC 契约")
class GroupBootstrapSeedIamBuiltinDataTest {

  private static final String SHARED = "it_shared";
  private static final String TENANT = "t_ut";

  private static final String ROOT_TEAM_ID = "it-root-team-nanoid-21x";

  private final DataSource ds = mock(DataSource.class);
  private final Connection conn = mock(Connection.class);

  private final Map<String, PreparedStatement> psBySql = new LinkedHashMap<>();

  private void wireConnection(boolean returningHasRow) throws SQLException {
    when(ds.getConnection()).thenReturn(conn);
    when(conn.prepareStatement(anyString()))
        .thenAnswer(
            inv -> {
              String sql = inv.getArgument(0, String.class);
              PreparedStatement existing = psBySql.get(sql);
              if (existing != null) {
                return existing;
              }
              PreparedStatement ps = mock(PreparedStatement.class);
              if (sql.contains(".iam_team(id,tenant_id,code,name,is_builtin)")) {
                ResultSet rs = mock(ResultSet.class);
                when(rs.next()).thenReturn(returningHasRow);
                when(rs.getString(1)).thenReturn(ROOT_TEAM_ID);
                when(ps.executeQuery()).thenReturn(rs);
              }
              psBySql.put(sql, ps);
              return ps;
            });
  }

  private PreparedStatement psOf(String sqlFragment) {
    return psBySql.entrySet().stream()
        .filter(e -> e.getKey().contains(sqlFragment))
        .map(Map.Entry::getValue)
        .findFirst()
        .orElseThrow(() -> new AssertionError("未 prepare 含片段的语句: " + sqlFragment));
  }

  private String sqlOf(String sqlFragment) {
    return psBySql.keySet().stream()
        .filter(sql -> sql.contains(sqlFragment))
        .findFirst()
        .orElseThrow(() -> new AssertionError("未 prepare 含片段的语句: " + sqlFragment));
  }

  @Test
  @DisplayName("单租户：8 条语句按序执行，schema 前缀 + tenant 绑定 + root id 跨语句传值")
  void singleTenant_preparesAndBindsInOrder() throws SQLException {
    wireConnection(true);
    GroupBootstrap.seedIamBuiltinData(ds, SHARED, List.of(TENANT));

    assertThat(psBySql).hasSize(8);
    assertThat(psBySql.keySet()).allSatisfy(sql -> assertThat(sql).contains(SHARED + "."));

    PreparedStatement team = psOf(".iam_team(id,tenant_id,code,name,is_builtin)");
    PreparedStatement path = psOf("SET path = id::text::public.ltree");
    PreparedStatement roleAdmin = psOf("'tenant_admin_role'");
    PreparedStatement roles = psOf("AS t(id, code, name, description)");
    PreparedStatement perms = psOf("iam_role_permission");
    PreparedStatement sysAdmin = psOf("'sys_admin'");
    PreparedStatement userTeam = psOf("iam_user_team");
    PreparedStatement grant = psOf("iam_acl_entry");

    InOrder order = inOrder(team, path, roleAdmin, roles, perms, sysAdmin, userTeam, grant);
    order.verify(team).executeQuery();
    order.verify(path).executeUpdate();
    order.verify(roleAdmin).executeUpdate();
    order.verify(roles).executeUpdate();
    order.verify(perms).executeUpdate();
    order.verify(sysAdmin).executeUpdate();
    order.verify(userTeam).executeUpdate();
    order.verify(grant).executeUpdate();

    verify(team)
        .setString(org.mockito.ArgumentMatchers.eq(1), org.mockito.ArgumentMatchers.anyString());
    verify(team).setString(2, TENANT);
    verify(path).setString(1, ROOT_TEAM_ID);
    verify(roleAdmin)
        .setString(org.mockito.ArgumentMatchers.eq(1), org.mockito.ArgumentMatchers.anyString());
    verify(roleAdmin).setString(2, TENANT);
    verify(roleAdmin).setString(3, ROOT_TEAM_ID);

    verify(roles).setString(1, TENANT);
    verify(roles).setString(2, ROOT_TEAM_ID);
    verify(roles)
        .setString(org.mockito.ArgumentMatchers.eq(3), org.mockito.ArgumentMatchers.anyString());
    verify(roles)
        .setString(org.mockito.ArgumentMatchers.eq(4), org.mockito.ArgumentMatchers.anyString());
    verify(roles)
        .setString(org.mockito.ArgumentMatchers.eq(5), org.mockito.ArgumentMatchers.anyString());
    verify(perms).setString(1, TENANT);
    verify(perms).setString(2, TENANT);

    verify(sysAdmin)
        .setString(org.mockito.ArgumentMatchers.eq(1), org.mockito.ArgumentMatchers.anyString());
    verify(sysAdmin).setString(2, TENANT);
    verify(sysAdmin).setString(3, ROOT_TEAM_ID);
    verify(userTeam)
        .setString(org.mockito.ArgumentMatchers.eq(1), org.mockito.ArgumentMatchers.anyString());
    verify(userTeam).setString(2, TENANT);
    verify(userTeam).setString(3, TENANT);
    verify(userTeam).setString(4, ROOT_TEAM_ID);

    verify(grant)
        .setString(org.mockito.ArgumentMatchers.eq(1), org.mockito.ArgumentMatchers.anyString());
    verify(grant).setString(2, TENANT);
    verify(grant).setString(3, ROOT_TEAM_ID);
    verify(grant).setString(4, TENANT);
    verify(grant).setString(5, TENANT);

    assertThat(sqlOf("iam_acl_entry"))
        .as("is_super grant 的 subject_type 必须是 USER")
        .contains("'IAM_TEAM', t.id, 'USER'");

    assertThat(sqlOf("iam_acl_entry"))
        .as("is_super grant 的 is_denied 必须是 FALSE")
        .contains("'USER', u.id, r.id, FALSE");
  }

  @Test
  @DisplayName("多租户：逐租户各取一次连接，租户码各绑各的（互不串）")
  void multipleTenants_seedEachWithOwnTenantCode() throws SQLException {
    wireConnection(true);
    GroupBootstrap.seedIamBuiltinData(ds, SHARED, List.of("ta", "tb"));

    assertThat(psBySql).hasSize(8);
    PreparedStatement team = psOf(".iam_team(id,tenant_id,code,name,is_builtin)");
    PreparedStatement sysAdmin = psOf("'sys_admin'");
    verify(team).setString(2, "ta");
    verify(team).setString(2, "tb");
    verify(sysAdmin).setString(2, "ta");
    verify(sysAdmin).setString(2, "tb");
    verify(ds, org.mockito.Mockito.times(2)).getConnection();
  }

  @Test
  @DisplayName("RETURNING 无行 → IllegalStateException（fail-fast，含租户标识）")
  void returningEmptyRow_failsFast() throws SQLException {
    wireConnection(false);

    assertThatThrownBy(() -> GroupBootstrap.seedIamBuiltinData(ds, SHARED, List.of(TENANT)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("root 团队 id")
        .hasMessageContaining(TENANT);
  }

  @Test
  @DisplayName("SQLException → IllegalStateException 包装（消息含 schema/租户，cause 保留）")
  void sqlException_wrappedAsIllegalState() throws SQLException {
    when(ds.getConnection()).thenThrow(new SQLException("pg down"));

    assertThatThrownBy(() -> GroupBootstrap.seedIamBuiltinData(ds, SHARED, List.of(TENANT)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("[GroupBootstrap] iam builtin seed failed")
        .hasMessageContaining(SHARED)
        .hasMessageContaining(TENANT)
        .hasCauseInstanceOf(SQLException.class);
  }
}
