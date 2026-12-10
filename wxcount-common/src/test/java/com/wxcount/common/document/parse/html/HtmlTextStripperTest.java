/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse.html;

import com.wxcount.common.exception.BadRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("HtmlTextStripper (jsoup strip HTML -> plain text)")
class HtmlTextStripperTest {

  @Test
  @DisplayName(
      "strip(<table>): strip tags, cell text collapsed to whitespace-separated plain text (EasyDoc sample id=75 fragment)")
  void shouldStripTableHtml() {

    String html =
        "<table><thead><tr><td>NAMES</td><td>STATUS</td></tr></thead>"
            + "<tbody><tr><td>prod.xinai.airflow-webserver</td><td>Up 7 days (healthy)</td></tr></tbody></table>";

    String text = HtmlTextStripper.strip(html);

    assertEquals("NAMES STATUS prod.xinai.airflow-webserver Up 7 days (healthy)", text);
  }

  @Test
  @DisplayName("strip(nested tags + extra whitespace): strip tags + collapse whitespace")
  void shouldStripNestedTagsAndCollapseWhitespace() {
    String html = "<div><p>Hello<b>World</b></p><p>Second paragraph</p></div>";

    String text = HtmlTextStripper.strip(html);

    assertEquals("HelloWorld Second paragraph", text);
  }

  @Test
  @DisplayName("strip(plain text without tags): returned as-is (trim leading/trailing whitespace)")
  void shouldReturnPlainTextTrimmed() {
    assertEquals("Plain text", HtmlTextStripper.strip("  Plain text  "));
  }

  @Test
  @DisplayName("strip(null): fail-fast throws BadRequestException (no empty-string fallback)")
  void shouldFailFastOnNull() {
    assertThrows(BadRequestException.class, () -> HtmlTextStripper.strip(null));
  }

  @Test
  @DisplayName(
      "strip(all tags no text): returns empty string (no content after stripping tags, caller should check blank and skip)")
  void shouldReturnEmptyWhenNoText() {
    assertEquals("", HtmlTextStripper.strip("<div></div>"));
  }
}
