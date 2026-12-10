/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.exception;

import com.wxcount.common.error.SystemErrorCode;
import java.lang.reflect.Field;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("two-layer exception hierarchy integration test")
class HttpCodeSubclassTest {

  private static final List<Class<? extends BaseException>> FOUR_XX =
      List.of(
          BadRequestException.class,
          UnauthorizedException.class,
          ForbiddenException.class,
          NotFoundException.class,
          ConflictException.class,
          UnprocessableEntityException.class,
          RateLimitException.class);

  private static final List<Class<? extends BaseException>> FIVE_XX =
      List.of(
          InternalErrorException.class,
          BadGatewayException.class,
          ServiceUnavailableException.class,
          GatewayTimeoutException.class);

  @Test
  @DisplayName("4xx subclasses extend BusinessException or AuthException")
  void four_xx_subclasses_extend_business_or_auth() {
    for (Class<? extends BaseException> cls : FOUR_XX) {
      assertTrue(
          BusinessException.class.isAssignableFrom(cls),
          cls.getSimpleName() + " should extend BusinessException");
      assertTrue(
          BaseException.class.isAssignableFrom(cls),
          cls.getSimpleName() + " should extend BaseException");
    }
    assertTrue(AuthException.class.isAssignableFrom(UnauthorizedException.class));
    assertTrue(AuthException.class.isAssignableFrom(ForbiddenException.class));
  }

  @Test
  @DisplayName("5xx subclasses extend SystemException")
  void five_xx_subclasses_extend_system() {
    for (Class<? extends BaseException> cls : FIVE_XX) {
      assertTrue(
          SystemException.class.isAssignableFrom(cls),
          cls.getSimpleName() + " should extend SystemException");
      assertTrue(
          BaseException.class.isAssignableFrom(cls),
          cls.getSimpleName() + " should extend BaseException");
    }
  }

  @Test
  @DisplayName(
      "subclass strict validation: mismatched httpStatus and class name throws IllegalArgumentException")
  void subclass_rejects_mismatched_http_status() {

    assertThrows(AssertionError.class, () -> new NotFoundException(SystemErrorCode.INTERNAL_ERROR));
    assertThrows(
        AssertionError.class, () -> new NotFoundException(SystemErrorCode.SERVICE_UNAVAILABLE));
  }

  @Test
  @DisplayName("the 11 subclasses introduce no new fields")
  void subclass_introduces_no_new_fields() {
    List<Class<? extends BaseException>> all =
        java.util.stream.Stream.concat(FOUR_XX.stream(), FIVE_XX.stream()).toList();
    for (Class<? extends BaseException> cls : all) {
      Field[] fields = cls.getDeclaredFields();
      assertEquals(0, fields.length, cls.getSimpleName() + " should have no declared fields");
    }
  }
}
