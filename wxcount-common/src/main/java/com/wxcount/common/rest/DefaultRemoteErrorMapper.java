/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.rest;

import com.wxcount.common.error.ErrorResponse;
import com.wxcount.common.error.SystemErrorCode;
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
import lombok.extern.slf4j.Slf4j;

@SuppressWarnings("PMD.CyclomaticComplexity")
@Slf4j
public final class DefaultRemoteErrorMapper implements RemoteErrorMapper {

  private final HttpMessageSerializer serializer;

  public DefaultRemoteErrorMapper(HttpMessageSerializer serializer) {
    this.serializer = serializer;
  }

  @Override
  public BaseException map(int status, String body, String reqUri) {
    ErrorResponse remote = parseRemoteErrorResponse(body);
    String override = "REST call failed: " + status + " " + reqUri;
    if (remote == null) {

      return status < 500
          ? new BusinessException(SystemErrorCode.INVALID_ARGUMENT, override)
          : new SystemException(SystemErrorCode.INTERNAL_ERROR, override);
    }
    RemoteErrorCode code = new RemoteErrorCode(remote.code(), remote.messageKey(), status);
    return mapStatusToException(status, code, remote.args());
  }

  private BaseException mapStatusToException(int status, RemoteErrorCode code, Object[] args) {
    return switch (status) {
      case 400 -> new BadRequestException(code, args);
      case 401 -> new UnauthorizedException(code, args);
      case 403 -> new ForbiddenException(code, args);
      case 404 -> new NotFoundException(code, args);
      case 409 -> new ConflictException(code, args);
      case 422 -> new UnprocessableEntityException(code, args);
      case 429 -> new RateLimitException(code, args);
      case 500 -> new InternalErrorException(code, args);
      case 502 -> new BadGatewayException(code, args);
      case 503 -> new ServiceUnavailableException(code, args);
      case 504 -> new GatewayTimeoutException(code, args);
      default ->
          (status >= 400 && status < 500)
              ? new BusinessException(code, args)
              : new SystemException(code, args);
    };
  }

  @SuppressWarnings("PMD.InvalidLogMessageFormat")
  private ErrorResponse parseRemoteErrorResponse(String body) {
    if (body == null || body.isBlank()) {
      return null;
    }
    try {
      return serializer.deserialize(body, ErrorResponse.class);
    } catch (SystemException e) {

      log.error("Failed to parse remote error response, body=[{}]", body, e);
      return null;
    }
  }
}
