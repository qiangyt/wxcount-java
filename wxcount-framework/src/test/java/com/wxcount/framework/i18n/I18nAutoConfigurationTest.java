package com.wxcount.framework.i18n;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class I18nAutoConfigurationTest {

  private final MessageSource messageSource =
      new I18nAutoConfiguration().messageSource(new I18nProperties());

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

  @Test
  @DisplayName("扩展点：additional-basenames 追加的 bundle 独有 key 被解析（消费方 bundle 挂进全局 MessageSource）")
  void shouldResolveAdditionalBasenameKey() {
    I18nProperties properties = new I18nProperties();
    properties.setAdditionalBasenames(List.of("i18n/test-extra-messages"));
    MessageSource source = new I18nAutoConfiguration().messageSource(properties);

    String resolved = source.getMessage("test.extra.only", null, Locale.CHINA);
    assertEquals("extra-bundle-only-value", resolved, "额外 basename 的独有 key 应解析到该 bundle 的值");
  }

  @Test
  @DisplayName("扩展点顺序：additional-basenames 在内置之后追加（同 key 内置先命中，不被额外 bundle 覆盖）")
  void shouldAppendAdditionalBasenamesAfterBuiltIns() {
    I18nProperties properties = new I18nProperties();
    properties.setAdditionalBasenames(List.of("i18n/test-extra-messages"));
    MessageSource source = new I18nAutoConfiguration().messageSource(properties);

    String resolved = source.getMessage("sys.internal_error", null, Locale.CHINA);
    assertNotEquals(
        "SHADOW_MARKER_FROM_EXTRA_BUNDLE",
        resolved,
        "内置 basename 应先于 additional-basenames 命中（同 key 不被额外 bundle 覆盖）");
  }

  private static void assertTranslationResolved(String key, String resolved) {
    assertTrue(resolved != null && !resolved.isBlank(), "resolved 应非空非 blank（key=" + key + "）");
    assertNotEquals(key, resolved, "resolved 不应等于 key 原文（key=" + key + "）");
    assertFalse(
        resolved.startsWith("sys."),
        "resolved 不应以 'sys.' 开头（疑似 fallback 到另一未翻译 key，resolved=" + resolved + "）");
  }
}
