/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.rest;

import com.wxcount.common.exception.BadGatewayException;
import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.BaseException;
import com.wxcount.common.exception.BusinessException;
import com.wxcount.common.exception.ConflictException;
import com.wxcount.common.exception.ForbiddenException;
import com.wxcount.common.exception.GatewayTimeoutException;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.common.exception.NotFoundException;
import com.wxcount.common.exception.RateLimitException;
import com.wxcount.common.exception.ServiceUnavailableException;
import com.wxcount.common.exception.SystemException;
import com.wxcount.common.exception.UnauthorizedException;
import com.wxcount.common.exception.UnprocessableEntityException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DefaultRemoteErrorMapperTest {

  private final HttpMessageSerializer serializer = new JacksonHttpMessageSerializer();
  private final DefaultRemoteErrorMapper mapper = new DefaultRemoteErrorMapper(serializer);

  @Test
  void testMap_400_returnsBadRequestException() {
    String body = "{\"code\":\"INVALID_ARG\",\"message\":\"Invalid argument\"}";
    BaseException ex = mapper.map(400, body, "/api/test");
    assertInstanceOf(BadRequestException.class, ex);
  }

  @Test
  void testMap_401_returnsUnauthorizedException() {
    String body = "{\"code\":\"UNAUTHORIZED\",\"message\":\"Not authenticated\"}";
    BaseException ex = mapper.map(401, body, "/api/test");
    assertInstanceOf(UnauthorizedException.class, ex);
  }

  @Test
  void testMap_403_returnsForbiddenException() {
    String body = "{\"code\":\"FORBIDDEN\",\"message\":\"Access denied\"}";
    BaseException ex = mapper.map(403, body, "/api/test");
    assertInstanceOf(ForbiddenException.class, ex);
  }

  @Test
  void testMap_404_returnsNotFoundException() {
    String body = "{\"code\":\"NOT_FOUND\",\"message\":\"Resource not found\"}";
    BaseException ex = mapper.map(404, body, "/api/test");
    assertInstanceOf(NotFoundException.class, ex);
  }

  @Test
  void testMap_409_returnsConflictException() {
    String body = "{\"code\":\"CONFLICT\",\"message\":\"Resource conflict\"}";
    BaseException ex = mapper.map(409, body, "/api/test");
    assertInstanceOf(ConflictException.class, ex);
  }

  @Test
  void testMap_422_returnsUnprocessableEntityException() {
    String body = "{\"code\":\"VALIDATION_ERROR\",\"message\":\"Validation failed\"}";
    BaseException ex = mapper.map(422, body, "/api/test");
    assertInstanceOf(UnprocessableEntityException.class, ex);
  }

  @Test
  void testMap_429_returnsRateLimitException() {
    String body = "{\"code\":\"RATE_LIMIT\",\"message\":\"Too many requests\"}";
    BaseException ex = mapper.map(429, body, "/api/test");
    assertInstanceOf(RateLimitException.class, ex);
  }

  @Test
  void testMap_500_returnsInternalErrorException() {
    String body = "{\"code\":\"INTERNAL_ERROR\",\"message\":\"Server error\"}";
    BaseException ex = mapper.map(500, body, "/api/test");
    assertInstanceOf(InternalErrorException.class, ex);
  }

  @Test
  void testMap_502_returnsBadGatewayException() {
    String body = "{\"code\":\"BAD_GATEWAY\",\"message\":\"Upstream error\"}";
    BaseException ex = mapper.map(502, body, "/api/test");
    assertInstanceOf(BadGatewayException.class, ex);
  }

  @Test
  void testMap_503_returnsServiceUnavailableException() {
    String body = "{\"code\":\"SERVICE_UNAVAILABLE\",\"message\":\"Service down\"}";
    BaseException ex = mapper.map(503, body, "/api/test");
    assertInstanceOf(ServiceUnavailableException.class, ex);
  }

  @Test
  void testMap_504_returnsGatewayTimeoutException() {
    String body = "{\"code\":\"GATEWAY_TIMEOUT\",\"message\":\"Timeout\"}";
    BaseException ex = mapper.map(504, body, "/api/test");
    assertInstanceOf(GatewayTimeoutException.class, ex);
  }

  @Test
  void testMap_other4xx_returnsBusinessException() {
    String body = "{\"code\":\"OTHER_ERROR\",\"message\":\"Other client error\"}";
    BaseException ex = mapper.map(418, body, "/api/test");
    assertInstanceOf(BusinessException.class, ex);
  }

  @Test
  void testMap_other5xx_returnsSystemException() {
    String body = "{\"code\":\"OTHER_ERROR\",\"message\":\"Other server error\"}";
    BaseException ex = mapper.map(599, body, "/api/test");
    assertInstanceOf(SystemException.class, ex);
  }

  @Test
  void testMap_nullBody_returnsBusinessExceptionFor4xx() {
    BaseException ex = mapper.map(400, null, "/api/test");
    assertInstanceOf(BusinessException.class, ex);

    assertTrue(ex.getMessage().contains("400"));
    assertTrue(ex.getMessage().contains("/api/test"));
  }

  @Test
  void testMap_nullBody_returnsSystemExceptionFor5xx() {
    BaseException ex = mapper.map(500, null, "/api/test");
    assertInstanceOf(SystemException.class, ex);
    assertTrue(ex.getMessage().contains("500"));
    assertTrue(ex.getMessage().contains("/api/test"));
  }

  @Test
  void testMap_blankBody_returnsBusinessExceptionFor4xx() {
    BaseException ex = mapper.map(400, "   ", "/api/test");
    assertInstanceOf(BusinessException.class, ex);
    assertTrue(ex.getMessage().contains("400"));
  }

  @Test
  void testMap_nonJsonBody_returnsBusinessExceptionFor4xx() {
    String nonJsonBody = "<html>Error page</html>";
    BaseException ex = mapper.map(400, nonJsonBody, "/api/test");
    assertInstanceOf(BusinessException.class, ex);
    assertTrue(ex.getMessage().contains("400"));
  }

  @Test
  void testMap_nonJsonBody_returnsSystemExceptionFor5xx() {
    String nonJsonBody = "<html>Error page</html>";
    BaseException ex = mapper.map(500, nonJsonBody, "/api/test");
    assertInstanceOf(SystemException.class, ex);
    assertTrue(ex.getMessage().contains("500"));
  }

  @Test
  void testMap_preservesErrorCodeFromRemote() {
    String body =
        "{\"code\":\"REMOTE-1001\",\"message\":\"Custom remote error\",\"messageKey\":\"custom.error\"}";
    BaseException ex = mapper.map(400, body, "/api/test");
    assertEquals("REMOTE-1001", ex.getCode());
  }

  @Test
  void testMap_withMessageKey_usesMessageKeyAsFallback() {

    String body = "{\"code\":\"ERR\",\"message\":\"Error\",\"messageKey\":\"err.invalid_arg\"}";
    BaseException ex = mapper.map(400, body, "/api/test");
    assertEquals("err.invalid_arg", ex.getMessage());
  }

  @Test
  void testMap_withoutMessageKey_messageIsNull() {

    String body = "{\"code\":\"ERR\",\"message\":\"Error\"}";
    BaseException ex = mapper.map(400, body, "/api/test");
    assertNull(ex.getMessage());
  }

  @Test
  void testMap_preservesArgsFromRemote() {
    String body = "{\"code\":\"ERR\",\"message\":\"Error\",\"args\":[\"arg1\",\"arg2\"]}";
    BaseException ex = mapper.map(400, body, "/api/test");
    assertNotNull(ex.getArgs());
    assertEquals(2, ex.getArgs().length);
    assertEquals("arg1", ex.getArgs()[0]);
  }
}
