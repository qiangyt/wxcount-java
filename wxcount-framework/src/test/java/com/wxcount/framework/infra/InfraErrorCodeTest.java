/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra;

import com.wxcount.common.error.ErrorCodeRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("InfraErrorCode")
class InfraErrorCodeTest {

  @Test
  @DisplayName("iter3-1 new error codes registration and semantics")
  void iter31ErrorCodesRegistered() {
    assertEquals(400, InfraErrorCode.UNSUPPORTED_CONVERT_FORMAT.httpStatus());
    assertEquals(400, InfraErrorCode.ZIP_UNSAFE_ENTRY.httpStatus());
    assertEquals(400, InfraErrorCode.ZIP_LIMIT_EXCEEDED.httpStatus());
    assertEquals(400, InfraErrorCode.EMBEDDING_CHUNK_TOO_LARGE.httpStatus());
    assertEquals(502, InfraErrorCode.CONVERT_FAILED.httpStatus());
    assertEquals(502, InfraErrorCode.EMBEDDING_FAILED.httpStatus());
    assertEquals("INFRA", InfraErrorCode.CONVERT_FAILED.modulePrefix());
    assertEquals("infra.convert.failed", InfraErrorCode.CONVERT_FAILED.messageKey());
  }

  @Test
  @DisplayName("iter3-1 new error codes: code is INFRA- prefix + 4-digit sequence")
  void iter31ErrorCodes_codeFormat() {
    assertEquals("INFRA-4002", InfraErrorCode.UNSUPPORTED_CONVERT_FORMAT.code());
    assertEquals("INFRA-4003", InfraErrorCode.ZIP_UNSAFE_ENTRY.code());
    assertEquals("INFRA-4004", InfraErrorCode.ZIP_LIMIT_EXCEEDED.code());
    assertEquals("INFRA-4005", InfraErrorCode.EMBEDDING_CHUNK_TOO_LARGE.code());
    assertEquals("INFRA-5003", InfraErrorCode.CONVERT_FAILED.code());
    assertEquals("INFRA-5004", InfraErrorCode.EMBEDDING_FAILED.code());
  }

  @Test
  @DisplayName("iter3-1 new error codes: messageKey and registration")
  void iter31ErrorCodes_messageKeyAndRegistration() {
    assertEquals(
        "infra.convert.unsupported_format", InfraErrorCode.UNSUPPORTED_CONVERT_FORMAT.messageKey());
    assertEquals("infra.zip.unsafe_entry", InfraErrorCode.ZIP_UNSAFE_ENTRY.messageKey());
    assertEquals("infra.zip.limit_exceeded", InfraErrorCode.ZIP_LIMIT_EXCEEDED.messageKey());
    assertEquals(
        "infra.embedding.chunk_too_large", InfraErrorCode.EMBEDDING_CHUNK_TOO_LARGE.messageKey());
    assertEquals("infra.embedding.failed", InfraErrorCode.EMBEDDING_FAILED.messageKey());

    assertTrue(ErrorCodeRegistry.isRegistered("INFRA-4002"), "INFRA-4002 should be registered");
    assertTrue(ErrorCodeRegistry.isRegistered("INFRA-5004"), "INFRA-5004 should be registered");
  }
}
