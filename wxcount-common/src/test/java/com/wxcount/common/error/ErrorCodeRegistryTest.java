/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.error;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("ErrorCodeRegistry registry")
class ErrorCodeRegistryTest {

  private static ErrorCode stub(String code) {
    return new ErrorCode() {
      @Override
      public String code() {
        return code;
      }

      @Override
      public String messageKey() {
        return "stub";
      }

      @Override
      public int httpStatus() {
        return 500;
      }

      @Override
      public String modulePrefix() {
        return "STUB";
      }

      @Override
      public int sequence() {
        return 1;
      }
    };
  }

  private Map<String, ErrorCode> savedRegistry;

  @BeforeEach
  void saveAndClear() {
    savedRegistry = ErrorCodeRegistry.snapshot();
    ErrorCodeRegistry.clear();
  }

  @AfterEach
  void restoreRegistry() {
    ErrorCodeRegistry.restore(savedRegistry);
  }

  @Test
  @DisplayName("register valid code -> registers successfully")
  void register_validCode_addsToRegistry() {
    ErrorCode ec = stub("TEST-0001");
    ErrorCodeRegistry.register(ec);
    assertTrue(ErrorCodeRegistry.isRegistered("TEST-0001"));
  }

  @Test
  @DisplayName("register duplicate code -> throws IllegalStateException")
  void register_duplicateCode_throwsISE() {
    ErrorCodeRegistry.register(stub("TEST-0001"));
    assertThrows(AssertionError.class, () -> ErrorCodeRegistry.register(stub("TEST-0001")));
  }

  @ParameterizedTest(name = "invalid code: {0}")
  @DisplayName("register invalid format -> throws IllegalArgumentException")
  @ValueSource(strings = {"test-0001", "TEST-001", "TEST-00001", "TEST0001"})
  void register_invalidCode_throwsIAE(String code) {
    ErrorCode invalid = stub(code);
    assertThrows(AssertionError.class, () -> ErrorCodeRegistry.register(invalid));
  }

  @Test
  @DisplayName("isRegistered registered code -> true")
  void isRegistered_registeredCode_returnsTrue() {
    ErrorCodeRegistry.register(stub("TEST-0001"));
    assertTrue(ErrorCodeRegistry.isRegistered("TEST-0001"));
  }

  @Test
  @DisplayName("isRegistered unregistered code -> false")
  void isRegistered_unregisteredCode_returnsFalse() {
    assertFalse(ErrorCodeRegistry.isRegistered("TEST-0001"));
  }

  @Test
  @DisplayName("find registered code -> Optional.of")
  void find_registeredCode_returnsOptionalOf() {
    ErrorCode ec = stub("TEST-0001");
    ErrorCodeRegistry.register(ec);
    Optional<ErrorCode> found = ErrorCodeRegistry.find("TEST-0001");
    assertTrue(found.isPresent());
    assertEquals("TEST-0001", found.get().code());
  }

  @Test
  @DisplayName("find unregistered code -> empty")
  void find_unregisteredCode_returnsEmpty() {
    assertTrue(ErrorCodeRegistry.find("TEST-0001").isEmpty());
  }

  @Test
  @DisplayName("clear empties the registry")
  void clear_emptiesRegistry() {
    ErrorCodeRegistry.register(stub("TEST-0001"));
    ErrorCodeRegistry.clear();
    assertEquals(0, ErrorCodeRegistry.size());
  }

  @Test
  @DisplayName("size is correct initially and after register")
  void size_initialAndAfterRegister() {
    assertEquals(0, ErrorCodeRegistry.size());
    ErrorCodeRegistry.register(stub("TEST-0001"));
    assertEquals(1, ErrorCodeRegistry.size());
    ErrorCodeRegistry.register(stub("TEST-0002"));
    assertEquals(2, ErrorCodeRegistry.size());
  }

  @Test
  @DisplayName("snapshot/restore restores the registry to the snapshot state")
  void snapshotRestore_restoresState() {
    ErrorCodeRegistry.register(stub("TEST-0001"));
    Map<String, ErrorCode> snap = ErrorCodeRegistry.snapshot();

    ErrorCodeRegistry.clear();
    ErrorCodeRegistry.register(stub("TEST-0002"));

    ErrorCodeRegistry.restore(snap);

    assertFalse(
        ErrorCodeRegistry.isRegistered("TEST-0002"),
        "restore should remove codes registered after the snapshot");
    assertTrue(
        ErrorCodeRegistry.isRegistered("TEST-0001"),
        "restore should restore the codes present at snapshot time");
    assertEquals(
        1, ErrorCodeRegistry.size(), "size after restore should equal the size at snapshot time");
  }
}
