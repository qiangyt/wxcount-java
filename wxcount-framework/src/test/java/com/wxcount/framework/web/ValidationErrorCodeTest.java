/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.ErrorCodeRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ValidationErrorCode")
class ValidationErrorCodeTest {

  @Test
  @DisplayName("code()=WXCOUNT-4000")
  void code() {
    assertThat(ValidationErrorCode.VALIDATION_FAILED.code()).isEqualTo("WXCOUNT-4000");
  }

  @Test
  @DisplayName("httpStatus()=400")
  void httpStatus() {
    assertThat(ValidationErrorCode.VALIDATION_FAILED.httpStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("isValid()==true (format ^[A-Z]+-\\d{4}$)")
  void isValid() {
    assertThat(ValidationErrorCode.VALIDATION_FAILED.isValid()).isTrue();
  }

  @Test
  @DisplayName("modulePrefix()==WXCOUNT (full name, not the abbreviation WX)")
  void modulePrefix() {
    assertThat(ValidationErrorCode.VALIDATION_FAILED.modulePrefix()).isEqualTo("WXCOUNT");
  }

  @Test
  @DisplayName("sequence()==4000")
  void sequence() {
    assertThat(ValidationErrorCode.VALIDATION_FAILED.sequence()).isEqualTo(4000);
  }

  @Test
  @DisplayName("static block has self-registered into ErrorCodeRegistry")
  void selfRegistered() {
    assertThat(ErrorCodeRegistry.isRegistered("WXCOUNT-4000")).isTrue();
    assertThat(ErrorCodeRegistry.find("WXCOUNT-4000"))
        .contains(ValidationErrorCode.VALIDATION_FAILED);
  }

  @Test
  @DisplayName("messageKey conforms to the wxcount.* namespace")
  void messageAndKey() {
    assertThat(ValidationErrorCode.VALIDATION_FAILED.messageKey()).startsWith("wxcount.");
    assertThat(ValidationErrorCode.VALIDATION_FAILED.messageKey()).isNotEmpty();
  }
}
