/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.error;

import com.wxcount.common.exception.BusinessException;
import com.wxcount.common.json.JacksonHelper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@DisplayName("ErrorResponse DTO")
class ErrorResponseTest {

  private static final ObjectMapper MAPPER = JacksonHelper.DEFAULT.objectMapper();

  private static ErrorCode stub(String code, String messageKey, int httpStatus) {
    return new ErrorCode() {
      @Override
      public String code() {
        return code;
      }

      @Override
      public String messageKey() {
        return messageKey;
      }

      @Override
      public int httpStatus() {
        return httpStatus;
      }

      @Override
      public String modulePrefix() {
        return "TST";
      }

      @Override
      public int sequence() {
        return 1;
      }
    };
  }

  @Test
  @DisplayName("constructor null args -> args stays null (field omitted)")
  void constructor_nullArgs_keepsNull() {
    ErrorResponse resp = new ErrorResponse("SYS-3001", "err", "biz", null);
    assertNull(resp.args());
  }

  @Test
  @DisplayName("constructor non-null args -> stores the reference")
  void constructor_nonNullArgs_storesReference() {
    Object[] args = {"v"};
    ErrorResponse resp = new ErrorResponse("SYS-3001", "err", "biz", args);
    assertArrayEquals(new Object[] {"v"}, resp.args());
    assertSame(args, resp.args());
  }

  @Test
  @DisplayName("of(BaseException) copies the fields")
  void of_baseException_copiesFields() {
    BusinessException ex =
        new BusinessException(stub("TST-4001", "biz", 400), "override", new Object[] {42}, null);
    ErrorResponse resp = ErrorResponse.of(ex);
    assertEquals("TST-4001", resp.code());
    assertEquals("override", resp.message());
    assertEquals("biz", resp.messageKey());
    assertArrayEquals(new Object[] {42}, resp.args());
  }

  @Test
  @DisplayName("Jackson serialization with null args omits the field")
  void jacksonSerialize_nullArgsOmitsField() throws Exception {
    ErrorResponse resp = new ErrorResponse("SYS-3001", "err", "biz", null);
    String json = MAPPER.writeValueAsString(resp);
    assertFalse(json.contains("\"args\""), "null args should be omitted: " + json);
  }

  @Test
  @DisplayName("Jackson deserialization round-trip")
  void jacksonDeserialize_validJson_returnsRecord() throws Exception {
    ErrorResponse original = new ErrorResponse("SYS-3001", "err", "biz", new Object[] {"v"});
    String json = MAPPER.writeValueAsString(original);
    ErrorResponse deserialized = MAPPER.readValue(json, ErrorResponse.class);
    assertEquals(original.code(), deserialized.code());
    assertEquals(original.message(), deserialized.message());
    assertArrayEquals(original.args(), deserialized.args());
  }
}
