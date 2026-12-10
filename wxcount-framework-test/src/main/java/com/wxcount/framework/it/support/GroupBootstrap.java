/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.it.support;

import com.wxcount.common.misc.NanoIdGenerator;
import com.wxcount.kailash.client.test.KailashSlot;
import com.wxcount.kailash.client.test.KailashSlotExtension;
import com.wxcount.kailash.plugin.pg.PgSeedSpec;
import com.wxcount.kailash.plugin.pg.PgSlotSpec;
import com.wxcount.kailash.plugin.rabbitmq.RabbitmqSlotSpec;
import com.wxcount.kailash.plugin.redis.KailashRedisSupport;
import com.wxcount.kailash.plugin.redis.RedisSeedSpec;
import com.wxcount.kailash.plugin.redis.RedisSlotSpec;
import com.wxcount.kailash.sdk.dto.SlotCredentials;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.springframework.test.context.DynamicPropertyRegistry;

@Slf4j
public final class GroupBootstrap {

  public static final String KAILASH_BASE_URL = resolveKailashBaseUrl();

  private static String resolveKailashBaseUrl() {
    return resolveKailashBaseUrl(System.getenv("KAILASH_HOST"), System.getenv("KAILASH_API_PORT"));
  }

  static String resolveKailashBaseUrl(String host, String port) {
    if (host != null && !host.isBlank() && port != null && !port.isBlank()) {
      return "http://" + host.trim() + ":" + port.trim();
    }
    throw new IllegalStateException(
        "KAILASH_HOST/KAILASH_API_PORT is not set (Kailash is a shared external deployment "
            + "since 2026-09-29; connection params live in the repo-root .env — 仓自足模型 "
            + "（2026-10-04 起）各仓自持 .env/.env.local 两层，非 workspace 根）. "
            + "Fix: export KAILASH_HOST=<ip> KAILASH_API_PORT=<port>, or run via the "
            + "repo build.py, which injects them from the repo-root env layers automatically.");
  }

  private static final String CALLER_APP = "wxcount-it";

  private static final String CALLER_RUN =
      "run-" + System.currentTimeMillis() + "-" + ProcessHandle.current().pid();

  public static PgSlotSpec pgSpec(String schemaSuffix, Boolean createSchemaPrivilege) {
    PgSlotSpec spec =
        new PgSlotSpec(schemaSuffix, new PgSeedSpec(List.of()), createSchemaPrivilege);
    spec.setCallerApp(CALLER_APP);
    spec.setCallerRun(CALLER_RUN);
    spec.setTimeoutSeconds(900);
    return spec;
  }

  public static RedisSlotSpec redisSpec() {
    RedisSlotSpec spec = new RedisSlotSpec(new RedisSeedSpec(List.of()));
    spec.setCallerApp(CALLER_APP);
    spec.setCallerRun(CALLER_RUN);
    spec.setTimeoutSeconds(900);
    return spec;
  }

  public static RabbitmqSlotSpec rabbitSpec(String vhostSuffix) {
    RabbitmqSlotSpec spec = new RabbitmqSlotSpec(vhostSuffix, null);
    spec.setCallerApp(CALLER_APP);
    spec.setCallerRun(CALLER_RUN);
    spec.setTimeoutSeconds(900);
    return spec;
  }

  public static KailashSlotExtension pgExtension(String schemaSuffix) {
    return KailashSlotExtension.forSpecWithoutSnapshot(
        KAILASH_BASE_URL, pgSpec(schemaSuffix, true), KAILASH_AUTH_USER, KAILASH_AUTH_PASSWORD);
  }

  public static KailashSlotExtension rabbitExtension(String vhostSuffix) {
    return KailashSlotExtension.forSpecWithoutSnapshot(
        KAILASH_BASE_URL, rabbitSpec(vhostSuffix), KAILASH_AUTH_USER, KAILASH_AUTH_PASSWORD);
  }

  public static String rabbitUri(KailashSlotExtension slot) {
    if (slot.slot() == null) {
      throw new IllegalStateException(
          "rabbit slot not acquired — call acquireNow() (or declare @RegisterExtension and let"
              + " beforeAll acquire) before reading the amqp uri");
    }
    return rabbitUri(slot.endpoint(), slot.credentials(), slot.resourceName());
  }

  static String rabbitUri(String endpoint, SlotCredentials credentials, String resourceName) {
    URI uri = URI.create(endpoint);
    return "amqp://%s:%s@%s:%d/%s"
        .formatted(
            credentials.username(),
            credentials.password(),
            uri.getHost(),
            uri.getPort(),
            resourceName);
  }

  public static final String KAILASH_AUTH_USER =
      System.getenv().getOrDefault("KAILASH_CLIENT_USER", "e2e-runner");

  public static final String KAILASH_AUTH_PASSWORD = requireE2ePassword();

  private static String requireE2ePassword() {
    return requireE2ePassword(System.getenv("KAILASH_CLIENT_PASSWORD"));
  }

  static String requireE2ePassword(String password) {
    if (password == null || password.isBlank()) {
      throw new IllegalStateException(
          "KAILASH_CLIENT_PASSWORD is not set (Kailash acquire requires auth since 2026-09-02). "
              + "Fix: export KAILASH_CLIENT_PASSWORD=<value from the repo-root .env.local — 仓自足模型 "
              + "（2026-10-04 起）各仓自持，非 workspace 根>, or run via the "
              + "repo build.py, which injects it from the repo-root env layers automatically.");
    }
    return password;
  }

  private static final Map<String, KailashSlot> SLOTS = new ConcurrentHashMap<>();

  private GroupBootstrap() {}

  public static String bootstrap(DynamicPropertyRegistry registry, GroupSpec spec) {
    return bootstrap(registry, spec, "tenant-");
  }

  @SuppressWarnings({"PMD.CloseResource", "PMD.UseConcurrentHashMap"})
  public static String bootstrap(
      DynamicPropertyRegistry registry, GroupSpec spec, String tenantBucketPrefix) {
    if (tenantBucketPrefix == null || tenantBucketPrefix.isBlank()) {
      throw new IllegalArgumentException(
          "tenantBucketPrefix must not be empty (default: \"tenant-\")");
    }
    String suffix =
        System.nanoTime() % 100_000 + "_" + Integer.toHexString(System.identityHashCode(spec));
    String sharedSchema = "shared_it_" + spec.groupName() + "_" + suffix;
    Map<String, String> tenantSchemas = new LinkedHashMap<>();
    for (String code : spec.tenantCodes()) {
      tenantSchemas.put(code, "tenant_" + code + "_" + suffix);
    }

    log.info(
        "[GroupBootstrap] group={} sharedSchema={} tenants={}",
        spec.groupName(),
        sharedSchema,
        tenantSchemas.keySet());

    KailashSlotExtension pgSlot =
        KailashSlotExtension.forSpec(
            KAILASH_BASE_URL,
            pgSpec(spec.groupName() + "_it_" + suffix, true),
            false,
            KAILASH_AUTH_USER,
            KAILASH_AUTH_PASSWORD);
    pgSlot.acquireNow();

    KailashSlot pg = pgSlot.slot();
    String pgSlotId = pg.slot().slotId();
    SLOTS.put(pgSlotId, pg);

    flywayAndSeed(pgSlot, spec, sharedSchema, tenantSchemas, tenantBucketPrefix);

    String redisSlotId = null;
    KailashSlotExtension redisSlot = null;
    if (spec.redis()) {
      redisSlot =
          KailashSlotExtension.forSpec(
              KAILASH_BASE_URL, redisSpec(), false, KAILASH_AUTH_USER, KAILASH_AUTH_PASSWORD);
      redisSlot.acquireNow();
      KailashSlot redis = redisSlot.slot();
      redisSlotId = redis.slot().slotId();
      SLOTS.put(redisSlotId, redis);
    }

    registerProperties(
        registry,
        spec,
        pgSlot,
        redisSlot,
        pgSlotId,
        redisSlotId,
        sharedSchema,
        tenantSchemas,
        tenantBucketPrefix);
    log.info("[GroupBootstrap] group={} bootstrap completed", spec.groupName());
    return suffix;
  }

  public static KailashSlot takeSlot(String slotId) {
    return SLOTS.remove(slotId);
  }

  public static void registerSlot(String slotId, KailashSlot slot) {
    SLOTS.put(slotId, slot);
  }

  @SuppressFBWarnings("REC_CATCH_EXCEPTION")
  private static void flywayAndSeed(
      KailashSlotExtension pgSlot,
      GroupSpec spec,
      String sharedSchema,
      Map<String, String> tenantSchemas,
      String tenantBucketPrefix) {
    HikariConfig config = new HikariConfig();
    config.setPoolName("group-bootstrap-" + spec.groupName());
    config.setJdbcUrl(pgSlot.endpoint());
    config.setUsername(pgSlot.credentials().username());
    config.setPassword(pgSlot.credentials().password());
    config.setMaximumPoolSize(4);
    config.setConnectionInitSql("SET search_path TO " + sharedSchema + ", public");
    try (HikariDataSource ds = new HikariDataSource(config)) {
      flyway(ds, spec.sharedMigrationLocation(), sharedSchema);
      insertTenants(ds, sharedSchema, tenantSchemas, tenantBucketPrefix);
      for (Map.Entry<String, String> e : tenantSchemas.entrySet()) {
        flyway(ds, "classpath:db/migration/tenant", e.getValue());
      }
      if (spec.seedHook() != null) {
        spec.seedHook().seed(ds, tenantSchemas, sharedSchema);
      }
    } catch (Exception e) {
      throw new IllegalStateException(
          "[GroupBootstrap] bootstrap failed, group=" + spec.groupName(), e);
    }
  }

  private static void flyway(DataSource ds, String location, String schema) {
    Flyway.configure()
        .dataSource(ds)
        .locations(location)
        .defaultSchema(schema)
        .placeholders(Map.of("schema", schema))
        .baselineOnMigrate(true)
        .load()
        .migrate();
  }

  @SuppressFBWarnings("SQL_PREPARED_STATEMENT_GENERATED_FROM_NONCONSTANT_STRING")
  public static void seedIamBuiltinData(
      DataSource ds, String sharedSchema, Iterable<String> tenantCodes) {
    for (String tenantCode : tenantCodes) {
      try (java.sql.Connection c = ds.getConnection()) {

        String rootTeamId = NanoIdGenerator.next();
        try (java.sql.PreparedStatement ps =
            c.prepareStatement(
                "INSERT INTO "
                    + sharedSchema
                    + ".iam_team(id,tenant_id,code,name,is_builtin)"
                    + " VALUES (?,?, 'root', '根团队', TRUE) RETURNING id")) {
          ps.setString(1, rootTeamId);
          ps.setString(2, tenantCode);
          try (java.sql.ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) {
              throw new IllegalStateException("iam builtin seed 未返回 root 团队 id: " + tenantCode);
            }
            rootTeamId = rs.getString(1);
          }
        }
        try (java.sql.PreparedStatement ps =
            c.prepareStatement(
                "UPDATE "
                    + sharedSchema
                    + ".iam_team SET path = id::text::public.ltree"
                    + " WHERE id = ?")) {
          ps.setString(1, rootTeamId);
          ps.executeUpdate();
        }

        try (java.sql.PreparedStatement ps =
                c.prepareStatement(
                    "INSERT INTO "
                        + sharedSchema
                        + ".iam_role(id,tenant_id,code,name,owner_team_id,is_super,is_builtin,description)"
                        + " SELECT ?, ?, 'tenant_admin_role', '租户管理员', id, TRUE, TRUE,"
                        + " '超级角色（is_super 特判全权，不装 code）'"
                        + " FROM "
                        + sharedSchema
                        + ".iam_team WHERE id = ?");
            java.sql.PreparedStatement ps2 =
                c.prepareStatement(
                    "INSERT INTO "
                        + sharedSchema
                        + ".iam_role(id,tenant_id,code,name,owner_team_id,is_super,is_builtin,description)"
                        + " SELECT t.id, ?, code, name, ?, FALSE, TRUE, description FROM (VALUES"
                        + " (?, 'reader', '只读者', 'kb_category 只读（KB_CATEGORY_READ）'),"
                        + " (?, 'editor', '编辑者', 'kb_category 读+写（KB_CATEGORY_READ/WRITE）'),"
                        + " (?, 'manager', '管理者', 'kb_category 全部（READ/WRITE/ADMIN/DELETE）')"
                        + ") AS t(id, code, name, description)");
            java.sql.PreparedStatement ps3 =
                c.prepareStatement(
                    "INSERT INTO "
                        + sharedSchema
                        + ".iam_role_permission(role_id, permission_code,"
                        + " tenant_id)"
                        + " SELECT r.id, c.code, ? FROM "
                        + sharedSchema
                        + ".iam_role r"
                        + " JOIN (VALUES"
                        + " ('reader', 'KB_CATEGORY_READ'),"
                        + " ('editor', 'KB_CATEGORY_READ'),"
                        + " ('editor', 'KB_CATEGORY_WRITE'),"
                        + " ('manager', 'KB_CATEGORY_READ'),"
                        + " ('manager', 'KB_CATEGORY_WRITE'),"
                        + " ('manager', 'KB_CATEGORY_ADMIN'),"
                        + " ('manager', 'KB_CATEGORY_DELETE')"
                        + ") AS c(role_code, code) ON r.code = c.role_code WHERE r.tenant_id = ?")) {
          ps.setString(1, NanoIdGenerator.next());
          ps.setString(2, tenantCode);
          ps.setString(3, rootTeamId);
          ps.executeUpdate();
          ps2.setString(1, tenantCode);
          ps2.setString(2, rootTeamId);
          ps2.setString(3, NanoIdGenerator.next());
          ps2.setString(4, NanoIdGenerator.next());
          ps2.setString(5, NanoIdGenerator.next());
          ps2.executeUpdate();
          ps3.setString(1, tenantCode);
          ps3.setString(2, tenantCode);
          ps3.executeUpdate();
        }

        try (java.sql.PreparedStatement ps =
                c.prepareStatement(
                    "INSERT INTO "
                        + sharedSchema
                        + ".iam_user(id,tenant_id,username,display_name,status,owner_team_id,is_builtin)"
                        + " SELECT ?, ?, 'sys_admin', '系统管理员', 'active', id, TRUE"
                        + " FROM "
                        + sharedSchema
                        + ".iam_team WHERE id = ?");
            java.sql.PreparedStatement ps2 =
                c.prepareStatement(
                    "INSERT INTO "
                        + sharedSchema
                        + ".iam_user_team(id,tenant_id,user_id,team_id,is_primary)"
                        + " SELECT ?, ?, u.id, t.id, TRUE FROM "
                        + sharedSchema
                        + ".iam_user u,"
                        + " "
                        + sharedSchema
                        + ".iam_team t"
                        + " WHERE u.tenant_id = ? AND u.username = 'sys_admin'"
                        + " AND t.id = ?")) {
          ps.setString(1, NanoIdGenerator.next());
          ps.setString(2, tenantCode);
          ps.setString(3, rootTeamId);
          ps.executeUpdate();
          ps2.setString(1, NanoIdGenerator.next());
          ps2.setString(2, tenantCode);
          ps2.setString(3, tenantCode);
          ps2.setString(4, rootTeamId);
          ps2.executeUpdate();
        }

        try (java.sql.PreparedStatement ps =
            c.prepareStatement(
                "INSERT INTO "
                    + sharedSchema
                    + ".iam_acl_entry(id,tenant_id,scope_resource_type,scope_resource_id,resource_type,"
                    + "resource_id,subject_type,subject_id,role_id,is_denied)"
                    + " SELECT ?, ?, 'NONE', '0', 'IAM_TEAM', t.id, 'USER', u.id, r.id, FALSE"
                    + " FROM "
                    + sharedSchema
                    + ".iam_team t, "
                    + sharedSchema
                    + ".iam_user u,"
                    + " "
                    + sharedSchema
                    + ".iam_role r"
                    + " WHERE t.id = ? AND u.tenant_id = ? AND u.username = 'sys_admin'"
                    + " AND r.tenant_id = ? AND r.code = 'tenant_admin_role'")) {
          ps.setString(1, NanoIdGenerator.next());
          ps.setString(2, tenantCode);
          ps.setString(3, rootTeamId);
          ps.setString(4, tenantCode);
          ps.setString(5, tenantCode);
          ps.executeUpdate();
        }
      } catch (java.sql.SQLException e) {
        throw new IllegalStateException(
            "[GroupBootstrap] iam builtin seed failed, sharedSchema="
                + sharedSchema
                + " tenant="
                + tenantCode,
            e);
      }
    }
  }

  @SuppressFBWarnings("SQL_PREPARED_STATEMENT_GENERATED_FROM_NONCONSTANT_STRING")
  static void insertTenants(
      DataSource ds,
      String sharedSchema,
      Map<String, String> tenantSchemas,
      String tenantBucketPrefix)
      throws java.sql.SQLException {
    for (Map.Entry<String, String> e : tenantSchemas.entrySet()) {
      try (java.sql.Connection c = ds.getConnection();
          java.sql.PreparedStatement ps =
              c.prepareStatement(
                  "INSERT INTO " + sharedSchema + ".plt_tenant(code,name,status) VALUES(?,?,?)");
          java.sql.PreparedStatement infraPs =
              c.prepareStatement(
                  "INSERT INTO "
                      + sharedSchema
                      + ".tangka_infra_location(tenant_id,db_schema,es_index_prefix,minio_bucket,redis_prefix,hatchet_tenant_key)"
                      + " VALUES(?,?,?,?,?,?)")) {
        ps.setString(1, e.getKey());
        ps.setString(2, e.getKey());
        ps.setString(3, "active");
        ps.executeUpdate();
        infraPs.setString(1, e.getKey());
        infraPs.setString(2, e.getValue());
        infraPs.setString(3, e.getValue());
        infraPs.setString(4, tenantBucketPrefix + e.getKey().replace('_', '-'));
        infraPs.setString(5, "t:" + e.getKey() + ":");
        infraPs.setString(6, e.getValue());
        infraPs.executeUpdate();
      }
    }
  }

  @SuppressWarnings("PMD.NPathComplexity")
  static void registerProperties(
      DynamicPropertyRegistry registry,
      GroupSpec spec,
      KailashSlotExtension pgSlot,
      KailashSlotExtension redisSlot,
      String pgSlotId,
      String redisSlotId,
      String sharedSchema,
      Map<String, String> tenantSchemas,
      String tenantBucketPrefix) {

    registry.add("wxcount.datasource.shared.url", pgSlot::endpoint);
    registry.add("wxcount.datasource.shared.username", () -> pgSlot.credentials().username());
    registry.add("wxcount.datasource.shared.password", () -> pgSlot.credentials().password());
    registry.add("wxcount.datasource.shared.driver-class-name", () -> "org.postgresql.Driver");
    registry.add("wxcount.datasource.shared.schema", () -> sharedSchema);
    registry.add("wxcount.datasource.shared.skip-migration", () -> "true");

    registry.add("wxcount.it.group.pg-slot", () -> pgSlotId);
    registry.add("wxcount.it.group.schema.shared", () -> sharedSchema);

    String broadcastPrefix =
        redisSlot != null && redisSlot.slot().channelPrefix() != null
            ? redisSlot.slot().channelPrefix()
            : sharedSchema;
    registry.add("wxcount.broadcast.global-channel-prefix", () -> broadcastPrefix);

    registry.add("wxcount.infra.minio.tenant-bucket-prefix", () -> tenantBucketPrefix);
    for (Map.Entry<String, String> e : tenantSchemas.entrySet()) {
      registry.add("wxcount.it.group.schema." + e.getKey(), e::getValue);
    }

    registry.add("wxcount.it.group.tenants", () -> String.join(",", spec.tenantCodes()));

    if (!spec.tenantCodes().isEmpty()) {
      registry.add("wxcount.it.group.default-tenant", () -> spec.tenantCodes().get(0));
    }
    if (redisSlot != null) {
      registry.add("wxcount.it.group.redis-slot", () -> redisSlotId);
      registry.add("spring.data.redis.host", () -> extractHost(redisSlot.endpoint()));
      registry.add("spring.data.redis.port", () -> extractPort(redisSlot.endpoint()));

      if (redisSlot.credentials() != null && redisSlot.credentials().username() != null) {
        registry.add("spring.data.redis.username", () -> redisSlot.credentials().username());
      }
      if (redisSlot.credentials() != null && redisSlot.credentials().password() != null) {
        registry.add("spring.data.redis.password", () -> redisSlot.credentials().password());
      }
      Integer dbIndex = KailashRedisSupport.parseDatabase(redisSlot.slot().resourceName());
      if (dbIndex != null) {

        registry.add("spring.data.redis.database", () -> dbIndex);
      }
    }
  }

  static String extractHost(String endpoint) {
    if (endpoint == null) {
      return "localhost";
    }
    int slash = endpoint.indexOf("//");
    if (slash < 0) {
      return "localhost";
    }
    String afterScheme = endpoint.substring(slash + 2);
    int colon = afterScheme.indexOf(':');
    return colon > 0 ? afterScheme.substring(0, colon) : afterScheme;
  }

  static String extractPort(String endpoint) {
    if (endpoint == null) {
      return "6379";
    }
    int slash = endpoint.indexOf("//");
    if (slash < 0) {
      return "6379";
    }
    String afterScheme = endpoint.substring(slash + 2);
    int colon = afterScheme.indexOf(':');
    return colon > 0 ? afterScheme.substring(colon + 1) : "6379";
  }
}
