package com.wxcount.common.error;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ErrorCode 接口契约")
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
  @DisplayName("合法错误码 IAM-1001 isValid 返回 true")
  void isValid_legalIam1001_returnsTrue() {
    assertTrue(iam1001().isValid());
  }

  @Test
  @DisplayName("合法错误码 KB-2001 isValid 返回 true")
  void isValid_legalKb2001_returnsTrue() {
    assertTrue(kb2001().isValid());
  }

  @Test
  @DisplayName("非法错误码（小写前缀）isValid 返回 false")
  void isValid_lowercasePrefix_returnsFalse() {
    assertFalse(lowercasePrefix().isValid());
  }

  @Test
  @DisplayName("非法错误码（3 位数字）isValid 返回 false")
  void isValid_threeDigits_returnsFalse() {
    assertFalse(threeDigits().isValid());
  }

  @Test
  @DisplayName("非法错误码（5 位数字）isValid 返回 false")
  void isValid_fiveDigits_returnsFalse() {
    assertFalse(fiveDigits().isValid());
  }

  @Test
  @DisplayName("非法错误码（无横线）isValid 返回 false")
  void isValid_noHyphen_returnsFalse() {
    assertFalse(noHyphen().isValid());
  }

  @Test
  @DisplayName("fullCode 返回 code 自身")
  void fullCode_returnsCode() {
    assertEquals("IAM-1001", iam1001().fullCode());
  }

  @Test
  @DisplayName("6 个核心方法均可访问")
  void sixCoreMethods_accessible() {
    ErrorCode ec = iam1001();
    assertEquals("IAM-1001", ec.code());
    assertEquals("iam.user.not_found", ec.messageKey());
    assertEquals(404, ec.httpStatus());
    assertEquals("IAM", ec.modulePrefix());
    assertEquals(1001, ec.sequence());
  }
}
