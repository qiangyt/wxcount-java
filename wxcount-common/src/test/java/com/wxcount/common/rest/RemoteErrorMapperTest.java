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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

@DisplayName("RemoteErrorMapper")
class RemoteErrorMapperTest {

  private RemoteErrorMapper mapper;

  @BeforeEach
  void setUp() {
    mapper = new DefaultRemoteErrorMapper(new JacksonHttpMessageSerializer());
  }

  private static String remoteBody(String code, String messageKey, Object[] args) {
    StringBuilder sb = new StringBuilder("{\"code\":\"");
    sb.append(code).append("\",\"messageKey\":\"").append(messageKey).append("\"");
    if (args != null) {
      sb.append(",\"args\":[");
      for (int i = 0; i < args.length; i++) {
        if (i > 0) {
          sb.append(",");
        }
        sb.append("\"").append(args[i]).append("\"");
      }
      sb.append("]");
    }
    return sb.append("}").toString();
  }

  @Test
  @DisplayName("404 -> NotFoundException, errorCode reuses the remote code/messageKey")
  void map_404_returnsNotFoundExceptionWithRemoteCode() {
    BaseException ex = mapper.map(404, remoteBody("IAM-1001", "iam.not_found", null), "GET /x");
    assertInstanceOf(NotFoundException.class, ex);
    assertEquals("IAM-1001", ex.getCode());
    assertEquals("iam.not_found", ex.getErrorCode().messageKey());
    assertEquals(404, ex.getHttpStatus());
  }

  @Test
  @DisplayName("400 -> BadRequestException")
  void map_400_returnsBadRequestException() {
    BaseException ex = mapper.map(400, remoteBody("B-1", "b", null), "POST /x");
    assertInstanceOf(BadRequestException.class, ex);
  }

  @Test
  @DisplayName("401 -> UnauthorizedException")
  void map_401_returnsUnauthorizedException() {
    assertInstanceOf(
        UnauthorizedException.class, mapper.map(401, remoteBody("U-1", "u", null), "GET /x"));
  }

  @Test
  @DisplayName("403 -> ForbiddenException")
  void map_403_returnsForbiddenException() {
    assertInstanceOf(
        ForbiddenException.class, mapper.map(403, remoteBody("F-1", "f", null), "GET /x"));
  }

  @Test
  @DisplayName("409 -> ConflictException")
  void map_409_returnsConflictException() {
    assertInstanceOf(
        ConflictException.class, mapper.map(409, remoteBody("C-1", "c", null), "POST /x"));
  }

  @Test
  @DisplayName("422 -> UnprocessableEntityException")
  void map_422_returnsUnprocessableEntityException() {
    assertInstanceOf(
        UnprocessableEntityException.class,
        mapper.map(422, remoteBody("U-1", "u", null), "POST /x"));
  }

  @Test
  @DisplayName("429 -> RateLimitException")
  void map_429_returnsRateLimitException() {
    assertInstanceOf(
        RateLimitException.class, mapper.map(429, remoteBody("R-1", "r", null), "GET /x"));
  }

  @Test
  @DisplayName("500 -> InternalErrorException")
  void map_500_returnsInternalErrorException() {
    assertInstanceOf(
        InternalErrorException.class, mapper.map(500, remoteBody("I-1", "i", null), "GET /x"));
  }

  @Test
  @DisplayName("502 -> BadGatewayException")
  void map_502_returnsBadGatewayException() {
    assertInstanceOf(
        BadGatewayException.class, mapper.map(502, remoteBody("BG-1", "bg", null), "GET /x"));
  }

  @Test
  @DisplayName("503 -> ServiceUnavailableException")
  void map_503_returnsServiceUnavailableException() {
    assertInstanceOf(
        ServiceUnavailableException.class,
        mapper.map(503, remoteBody("SU-1", "su", null), "GET /x"));
  }

  @Test
  @DisplayName("504 -> GatewayTimeoutException")
  void map_504_returnsGatewayTimeoutException() {
    assertInstanceOf(
        GatewayTimeoutException.class, mapper.map(504, remoteBody("GT-1", "gt", null), "GET /x"));
  }

  @Test
  @DisplayName("args are cloned from the remote args")
  void map_argsClonedFromRemote() {
    BaseException ex =
        mapper.map(404, remoteBody("IAM-1001", "iam.not_found", new Object[] {"foo"}), "GET /x");
    assertEquals(1, ex.getArgs().length);
    assertEquals("foo", ex.getArgs()[0]);
  }

  @Test
  @DisplayName("4xx unrecognized status -> BusinessException (range fallback)")
  void map_unknown4xx_returnsBusinessException() {

    assertInstanceOf(
        BusinessException.class, mapper.map(418, remoteBody("X-1", "x", null), "GET /x"));
  }

  @Test
  @DisplayName("5xx unrecognized status -> SystemException (range fallback)")
  void map_unknown5xx_returnsSystemException() {

    assertInstanceOf(
        SystemException.class, mapper.map(510, remoteBody("X-1", "x", null), "GET /x"));
  }

  @Test
  @DisplayName(
      "body not in ErrorResponse format + 4xx -> BusinessException + local INVALID_ARGUMENT")
  void map_nonErrorResponseBody4xx_fallsBackToBusinessException() {
    BaseException ex = mapper.map(400, "<html>Bad Gateway</html>", "GET /x");
    assertInstanceOf(BusinessException.class, ex);
    assertEquals("SYS-3007", ex.getCode());
  }

  @Test
  @DisplayName("body not in ErrorResponse format + 5xx -> SystemException + local INTERNAL_ERROR")
  void map_nonErrorResponseBody5xx_fallsBackToSystemException() {
    BaseException ex = mapper.map(502, "<html>Bad Gateway</html>", "GET /x");
    assertInstanceOf(SystemException.class, ex);
    assertEquals("SYS-3001", ex.getCode());
  }

  @Test
  @DisplayName("empty body -> falls back to the local error code")
  void map_emptyBody_fallsBack() {
    BaseException ex = mapper.map(500, "", "GET /x");
    assertInstanceOf(SystemException.class, ex);
    assertEquals("SYS-3001", ex.getCode());
  }
}
