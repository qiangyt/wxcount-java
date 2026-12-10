/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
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
  @DisplayName(
      "multi-basename merge: sys.internal_error of wxcount-messages is translated (resolved is not the key literal)")
  void shouldResolveWxcountMessagesKey() {
    String resolved = messageSource.getMessage("sys.internal_error", null, Locale.CHINA);
    assertTranslationResolved("sys.internal_error", resolved);
  }

  @Test
  @DisplayName(
      "multi-basename merge: sys.service_unavailable of wxcount-messages is translated (resolved is not the key literal)")
  void shouldResolveAnotherWxcountMessagesKey() {
    String resolved = messageSource.getMessage("sys.service_unavailable", null, Locale.CHINA);
    assertTranslationResolved("sys.service_unavailable", resolved);
  }

  @Test
  @DisplayName(
      "English default: a locale without a dedicated file falls back to the root bundle (English)")
  void shouldResolveNonZhLocaleToEnglishDefault() {

    String resolved = messageSource.getMessage("sys.internal_error", null, Locale.FRANCE);
    assertEquals("Internal server error", resolved);
  }

  @Test
  @DisplayName(
      "extension point: a key unique to a bundle appended via additional-basenames is resolved (consumer bundle mounted into the global MessageSource)")
  void shouldResolveAdditionalBasenameKey() {
    I18nProperties properties = new I18nProperties();
    properties.setAdditionalBasenames(List.of("i18n/test-extra-messages"));
    MessageSource source = new I18nAutoConfiguration().messageSource(properties);

    String resolved = source.getMessage("test.extra.only", null, Locale.CHINA);
    assertEquals(
        "extra-bundle-only-value",
        resolved,
        "the key unique to the extra basename should resolve to that bundle's value");
  }

  @Test
  @DisplayName(
      "extension point: an additional basename already carrying the classpath: prefix is used as-is (idempotent normalization, no double prefix)")
  void shouldKeepAlreadyPrefixedAdditionalBasename() {
    I18nProperties properties = new I18nProperties();
    properties.setAdditionalBasenames(List.of("classpath:i18n/test-extra-messages"));
    MessageSource source = new I18nAutoConfiguration().messageSource(properties);

    String resolved = source.getMessage("test.extra.only", null, Locale.CHINA);
    assertEquals("extra-bundle-only-value", resolved);
  }

  @Test
  @DisplayName(
      "extension point order: additional-basenames appended after built-ins (same key hits built-in first, not overridden by extra bundle)")
  void shouldAppendAdditionalBasenamesAfterBuiltIns() {
    I18nProperties properties = new I18nProperties();
    properties.setAdditionalBasenames(List.of("i18n/test-extra-messages"));
    MessageSource source = new I18nAutoConfiguration().messageSource(properties);

    String resolved = source.getMessage("sys.internal_error", null, Locale.CHINA);
    assertNotEquals(
        "SHADOW_MARKER_FROM_EXTRA_BUNDLE",
        resolved,
        "built-in basename should hit before additional-basenames (same key not overridden by extra bundle)");
  }

  private static void assertTranslationResolved(String key, String resolved) {
    assertTrue(
        resolved != null && !resolved.isBlank(),
        "resolved should be non-null and non-blank (key=" + key + ")");
    assertNotEquals(key, resolved, "resolved should not equal the key literal (key=" + key + ")");
    assertFalse(
        resolved.startsWith("sys."),
        "resolved should not start with 'sys.' (suspected fallback to another untranslated key, resolved="
            + resolved
            + ")");
  }
}
