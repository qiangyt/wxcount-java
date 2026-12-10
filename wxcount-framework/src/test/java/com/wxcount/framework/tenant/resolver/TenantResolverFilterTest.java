/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant.resolver;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.framework.tenant.TenantErrorCode;
import com.wxcount.framework.tenant.ThreadLocalTenantContext;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TenantResolverFilterTest {

  private TenantResolverChain chain;
  private ThreadLocalTenantContext tenantContext;
  private TenantResolverFilter filter;

  @BeforeEach
  void setUp() {
    chain = mock(TenantResolverChain.class);
    tenantContext = new ThreadLocalTenantContext();

    filter = new TenantResolverFilter(chain, tenantContext, java.util.Set.of());
  }

  @AfterEach
  void tearDown() {
    tenantContext.clear();
  }

  @Test
  @DisplayName("business path chain miss → throws BadRequestException(REQUEST_MISSING)")
  void business_path_chain_miss_throws_request_missing() {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/_test/probe");
    when(chain.resolve(any())).thenReturn(Optional.empty());

    BadRequestException ex =
        assertThrows(
            BadRequestException.class,
            () -> filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain()));

    assertEquals(TenantErrorCode.REQUEST_MISSING, ex.getErrorCode());
    assertEquals(400, ex.getHttpStatus());
  }

  @Test
  @DisplayName("devtools path excluded: chain not called, TenantContext not written")
  void devtools_path_excluded() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/devtools/tenant");

    filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

    verify(chain, never()).resolve(any());
    assertTrue(tenantContextEmpty());
  }

  @Test
  @DisplayName("actuator path excluded: chain not called, TenantContext not written")
  void actuator_path_excluded() throws Exception {
    MockHttpServletRequest request =
        new MockHttpServletRequest("GET", "/actuator/health/readiness");

    filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

    verify(chain, never()).resolve(any());
    assertTrue(tenantContextEmpty());
  }

  @Test
  @DisplayName("idp path excluded: chain not called, TenantContext not written")
  void idp_path_excluded() throws Exception {

    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/idp/api/login");

    filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

    verify(chain, never()).resolve(any());
    assertTrue(tenantContextEmpty());
  }

  @Test
  @DisplayName("chain hit → writes TenantContext, finally cleans up")
  void chain_hit_sets_and_clears_context() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/_test/probe");
    when(chain.resolve(any())).thenReturn(Optional.of("guolian"));

    filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

    assertTrue(tenantContextEmpty());
  }

  @Test
  @DisplayName("custom prefix configured → default exclusions still apply (append semantics)")
  void custom_prefix_default_exclusions_still_apply() throws Exception {

    TenantResolverFilter appendFilter =
        new TenantResolverFilter(chain, tenantContext, java.util.Set.of("/internal/"));
    when(chain.resolve(any())).thenReturn(Optional.of("guolian"));
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");

    appendFilter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

    verify(chain, never()).resolve(any());
    assertTrue(tenantContextEmpty());
  }

  @Test
  @DisplayName("custom prefix configured → custom prefix also excluded")
  void custom_prefix_also_excluded() throws Exception {
    TenantResolverFilter appendFilter =
        new TenantResolverFilter(chain, tenantContext, java.util.Set.of("/internal/"));
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/probe");

    appendFilter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

    verify(chain, never()).resolve(any());
    assertTrue(tenantContextEmpty());
  }

  private boolean tenantContextEmpty() {
    try {
      tenantContext.getCurrentTenantCode();
      return false;
    } catch (com.wxcount.framework.tenant.TenantContextNotSetException e) {
      return true;
    }
  }
}
