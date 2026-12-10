/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.routing;

import com.wxcount.framework.tenant.TenantContext;
import com.wxcount.framework.tenant.TenantContextNotSetException;
import java.sql.Connection;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TenantRoutingDataSourceTest {

  private TenantContext tenantContext;
  private TenantDataSourceLookup lookup;
  private DataSource guolianDs;
  private DataSource minshengDs;

  @BeforeEach
  void setUp() throws Exception {
    tenantContext = mock(TenantContext.class);
    lookup = mock(TenantDataSourceLookup.class);
    guolianDs = mock(DataSource.class);
    minshengDs = mock(DataSource.class);
    when(guolianDs.getConnection()).thenReturn(mock(Connection.class));
    when(minshengDs.getConnection()).thenReturn(mock(Connection.class));
  }

  @Test
  @DisplayName("determineCurrentLookupKey returns the current TenantContext code")
  void determineCurrentLookupKey_returnsCurrentCode() {
    when(tenantContext.getCurrentTenantCode()).thenReturn("guolian");

    TenantRoutingDataSource ds = new TenantRoutingDataSource(tenantContext, lookup);

    Object key = invokeDeterministicCurrentLookupKey(ds);

    assertEquals("guolian", key);
  }

  @Test
  @DisplayName("refreshTargetDataSources sets the routing mapping correctly")
  void refreshTargetDataSources_setsCorrectMapping() throws Exception {
    when(tenantContext.getCurrentTenantCode()).thenReturn("minsheng");
    when(lookup.getAllTargetDataSources()).thenReturn(Map.of("minsheng", minshengDs));

    when(lookup.getDataSource("minsheng")).thenReturn(minshengDs);

    TenantRoutingDataSource ds = new TenantRoutingDataSource(tenantContext, lookup);
    ds.refreshTargetDataSources();

    ds.getConnection();
    verify(minshengDs).getConnection();
  }

  @Test
  @DisplayName("fail-fast when TenantContext is not set (lookup not called)")
  void getConnection_propagates_when_context_not_set() {
    when(tenantContext.getCurrentTenantCode())
        .thenThrow(new TenantContextNotSetException("not set"));

    TenantRoutingDataSource ds = new TenantRoutingDataSource(tenantContext, lookup);
    assertThrows(TenantContextNotSetException.class, ds::getConnection);
    verifyNoInteractions(lookup);
  }

  private Object invokeDeterministicCurrentLookupKey(TenantRoutingDataSource ds) {
    try {
      var method = TenantRoutingDataSource.class.getDeclaredMethod("determineCurrentLookupKey");
      method.setAccessible(true);
      return method.invoke(ds);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }
}
