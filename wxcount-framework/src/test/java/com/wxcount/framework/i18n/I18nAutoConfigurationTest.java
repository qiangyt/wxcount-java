package com.wxcount.framework.i18n;

import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class I18nAutoConfigurationTest {

  private final MessageSource messageSource = new I18nAutoConfiguration().messageSource();

  @Test
  @DisplayName("多 basename 合并：wxcount-messages 的 sys.internal_error 被翻译（resolved 非 key 原文）")
  void shouldResolveWxcountMessagesKey() {
    String resolved = messageSource.getMessage("sys.internal_error", null, Locale.CHINA);
    assertTranslationResolved("sys.internal_error", resolved);
  }

  @Test
  @DisplayName("多 basename 合并：wxcount-messages 的 sys.service_unavailable 被翻译（resolved 非 key 原文）")
  void shouldResolveAnotherWxcountMessagesKey() {
    String resolved = messageSource.getMessage("sys.service_unavailable", null, Locale.CHINA);
    assertTranslationResolved("sys.service_unavailable", resolved);
  }

  private static void assertTranslationResolved(String key, String resolved) {
    assertTrue(resolved != null && !resolved.isBlank(), "resolved 应非空非 blank（key=" + key + "）");
    assertNotEquals(key, resolved, "resolved 不应等于 key 原文（key=" + key + "）");
    assertFalse(
        resolved.startsWith("sys."),
        "resolved 不应以 'sys.' 开头（疑似 fallback 到另一未翻译 key，resolved=" + resolved + "）");
  }
}
