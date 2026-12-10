package com.wxcount.framework.tenant.resolver;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.framework.tenant.TenantErrorCode;
import com.wxcount.framework.tenant.TenantNotFoundException;
import com.wxcount.framework.tenant.routing.TenantDataSourceLookup;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TenantResolverChainTest {

  private TenantResolver headerResolver;
  private TenantResolver jwtResolver;
  private TenantDataSourceLookup lookup;
  private HttpServletRequest request;

  @BeforeEach
  void setUp() {
    headerResolver = mock(TenantResolver.class);
    jwtResolver = mock(TenantResolver.class);
    lookup = mock(TenantDataSourceLookup.class);
    request = mock(HttpServletRequest.class);

    when(lookup.getCodeToSchemaView()).thenReturn(Map.of("guolian", "tenant_guolian"));
  }

  @Test
  @DisplayName("header 命中：返回 code，跳过 jwt resolver")
  void header_hit_short_circuits() {
    when(headerResolver.resolve(request)).thenReturn(Optional.of("guolian"));

    TenantResolverChain chain =
        new TenantResolverChain(List.of(headerResolver, jwtResolver), lookup);

    Optional<String> result = chain.resolve(request);

    assertTrue(result.isPresent());
    assertEquals("guolian", result.get());
    verify(jwtResolver, never()).resolve(any());
  }

  @Test
  @DisplayName("header 未命中、jwt 命中：返回 jwt code")
  void header_miss_jwt_hit() {
    when(headerResolver.resolve(request)).thenReturn(Optional.empty());
    when(jwtResolver.resolve(request)).thenReturn(Optional.of("guolian"));

    TenantResolverChain chain =
        new TenantResolverChain(List.of(headerResolver, jwtResolver), lookup);

    Optional<String> result = chain.resolve(request);

    assertEquals(Optional.of("guolian"), result);
    verify(headerResolver, times(1)).resolve(request);
    verify(jwtResolver, times(1)).resolve(request);
  }

  @Test
  @DisplayName("全部 resolver 未命中：返 empty（chain 自身不 fail-fast，filter 决策）")
  void all_miss_returns_empty() {
    when(headerResolver.resolve(request)).thenReturn(Optional.empty());
    when(jwtResolver.resolve(request)).thenReturn(Optional.empty());

    TenantResolverChain chain =
        new TenantResolverChain(List.of(headerResolver, jwtResolver), lookup);

    assertTrue(chain.resolve(request).isEmpty());
  }

  @Test
  @DisplayName("header 抛 BadRequestException：立即向上抛，jwt 不尝试")
  void illegal_format_propagates() {
    when(headerResolver.resolve(request))
        .thenThrow(new BadRequestException(TenantErrorCode.INVALID_CODE_FORMAT, "非法格式"));

    TenantResolverChain chain =
        new TenantResolverChain(List.of(headerResolver, jwtResolver), lookup);

    assertThrows(BadRequestException.class, () -> chain.resolve(request));
    verify(jwtResolver, never()).resolve(any());
  }

  @Test
  @DisplayName("code 解析到但未注册：抛 TenantNotFoundException")
  void unregistered_code_throws_not_found() {
    when(headerResolver.resolve(request)).thenReturn(Optional.of("ghost"));
    when(lookup.getCodeToSchemaView()).thenReturn(Map.of("guolian", "tenant_guolian"));

    TenantResolverChain chain =
        new TenantResolverChain(List.of(headerResolver, jwtResolver), lookup);

    assertThrows(TenantNotFoundException.class, () -> chain.resolve(request));
  }
}
