/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.error;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ErrorCode interface contract")
class ErrorCodeTest {

  private static ErrorCode iam1001() {
    return new ErrorCode() {
      @Override
      public String code() {
        return "IAM-1001";
      }

      @Override
      public String messageKey() {
        return "iam.user.not_found";
      }

      @Override
      public int httpStatus() {
        return 404;
      }

      @Override
      public String modulePrefix() {
        return "IAM";
      }

      @Override
      public int sequence() {
        return 1001;
      }
    };
  }

  private static ErrorCode kb2001() {
    return new ErrorCode() {
      @Override
      public String code() {
        return "KB-2001";
      }

      @Override
      public String messageKey() {
        return "kb.not_found";
      }

      @Override
      public int httpStatus() {
        return 404;
      }

      @Override
      public String modulePrefix() {
        return "KB";
      }

      @Override
      public int sequence() {
        return 2001;
      }
    };
  }

  private static ErrorCode lowercasePrefix() {
    return new ErrorCode() {
      @Override
      public String code() {
        return "iam-1001";
      }

      @Override
      public String messageKey() {
        return "";
      }

      @Override
      public int httpStatus() {
        return 400;
      }

      @Override
      public String modulePrefix() {
        return "iam";
      }

      @Override
      public int sequence() {
        return 1001;
      }
    };
  }

  private static ErrorCode threeDigits() {
    return new ErrorCode() {
      @Override
      public String code() {
        return "IAM-001";
      }

      @Override
      public String messageKey() {
        return "";
      }

      @Override
      public int httpStatus() {
        return 400;
      }

      @Override
      public String modulePrefix() {
        return "IAM";
      }

      @Override
      public int sequence() {
        return 1;
      }
    };
  }

  private static ErrorCode fiveDigits() {
    return new ErrorCode() {
      @Override
      public String code() {
        return "IAM-10001";
      }

      @Override
      public String messageKey() {
        return "";
      }

      @Override
      public int httpStatus() {
        return 400;
      }

      @Override
      public String modulePrefix() {
        return "IAM";
      }

      @Override
      public int sequence() {
        return 10001;
      }
    };
  }

  private static ErrorCode noHyphen() {
    return new ErrorCode() {
      @Override
      public String code() {
        return "IAM1001";
      }

      @Override
      public String messageKey() {
        return "";
      }

      @Override
      public int httpStatus() {
        return 400;
      }

      @Override
      public String modulePrefix() {
        return "IAM";
      }

      @Override
      public int sequence() {
        return 1001;
      }
    };
  }

  @Test
  @DisplayName("valid error code IAM-1001 isValid returns true")
  void isValid_legalIam1001_returnsTrue() {
    assertTrue(iam1001().isValid());
  }

  @Test
  @DisplayName("valid error code KB-2001 isValid returns true")
  void isValid_legalKb2001_returnsTrue() {
    assertTrue(kb2001().isValid());
  }

  @Test
  @DisplayName("invalid error code (lowercase prefix) isValid returns false")
  void isValid_lowercasePrefix_returnsFalse() {
    assertFalse(lowercasePrefix().isValid());
  }

  @Test
  @DisplayName("invalid error code (3 digits) isValid returns false")
  void isValid_threeDigits_returnsFalse() {
    assertFalse(threeDigits().isValid());
  }

  @Test
  @DisplayName("invalid error code (5 digits) isValid returns false")
  void isValid_fiveDigits_returnsFalse() {
    assertFalse(fiveDigits().isValid());
  }

  @Test
  @DisplayName("invalid error code (no hyphen) isValid returns false")
  void isValid_noHyphen_returnsFalse() {
    assertFalse(noHyphen().isValid());
  }

  @Test
  @DisplayName("fullCode returns the code itself")
  void fullCode_returnsCode() {
    assertEquals("IAM-1001", iam1001().fullCode());
  }

  @Test
  @DisplayName("preserveRawMessage defaults to false (opt-in semantic flag)")
  void preserveRawMessage_defaultFalse() {
    assertFalse(iam1001().preserveRawMessage());
  }

  @Test
  @DisplayName("all 6 core methods are accessible")
  void sixCoreMethods_accessible() {
    ErrorCode ec = iam1001();
    assertEquals("IAM-1001", ec.code());
    assertEquals("iam.user.not_found", ec.messageKey());
    assertEquals(404, ec.httpStatus());
    assertEquals("IAM", ec.modulePrefix());
    assertEquals(1001, ec.sequence());
  }
}
