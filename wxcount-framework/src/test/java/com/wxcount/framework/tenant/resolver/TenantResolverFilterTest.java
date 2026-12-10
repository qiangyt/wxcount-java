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
  @DisplayName("业务路径 chain 未命中 → 抛 BadRequestException(REQUEST_MISSING)")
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
  @DisplayName("devtools 路径被排除：不调 chain、不写 TenantContext")
  void devtools_path_excluded() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/devtools/tenant");

    filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

    verify(chain, never()).resolve(any());
    assertTrue(tenantContextEmpty());
  }

  @Test
  @DisplayName("actuator 路径被排除：不调 chain、不写 TenantContext")
  void actuator_path_excluded() throws Exception {
    MockHttpServletRequest request =
        new MockHttpServletRequest("GET", "/actuator/health/readiness");

    filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

    verify(chain, never()).resolve(any());
    assertTrue(tenantContextEmpty());
  }

  @Test
  @DisplayName("chain 命中 → 写 TenantContext，finally 清理")
  void chain_hit_sets_and_clears_context() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/_test/probe");
    when(chain.resolve(any())).thenReturn(Optional.of("guolian"));

    filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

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
