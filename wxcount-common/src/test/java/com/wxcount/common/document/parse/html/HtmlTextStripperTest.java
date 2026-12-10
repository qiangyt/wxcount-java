package com.wxcount.common.document.parse.html;

import com.wxcount.common.exception.BadRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("HtmlTextStripper（jsoup strip HTML → 纯文本）")
class HtmlTextStripperTest {

  @Test
  @DisplayName("strip(<table>): 剔除标签，单元格文本折叠为空白分隔纯文本（EasyDoc 样本 id=75 片段）")
  void shouldStripTableHtml() {

    String html =
        "<table><thead><tr><td>NAMES</td><td>STATUS</td></tr></thead>"
            + "<tbody><tr><td>prod.xinai.airflow-webserver</td><td>Up 7 days (healthy)</td></tr></tbody></table>";

    String text = HtmlTextStripper.strip(html);

    assertEquals("NAMES STATUS prod.xinai.airflow-webserver Up 7 days (healthy)", text);
  }

  @Test
  @DisplayName("strip(嵌套标签 + 多余空白): 标签剔除 + 空白折叠")
  void shouldStripNestedTagsAndCollapseWhitespace() {
    String html = "<div><p>你好<b>世界</b></p><p>第二段</p></div>";

    String text = HtmlTextStripper.strip(html);

    assertEquals("你好世界 第二段", text);
  }

  @Test
  @DisplayName("strip(纯文本无标签): 原样返回（去首尾空白）")
  void shouldReturnPlainTextTrimmed() {
    assertEquals("纯文本", HtmlTextStripper.strip("  纯文本  "));
  }

  @Test
  @DisplayName("strip(null): fail-fast 抛 BadRequestException（不返回空串兜底）")
  void shouldFailFastOnNull() {
    assertThrows(BadRequestException.class, () -> HtmlTextStripper.strip(null));
  }

  @Test
  @DisplayName("strip(全标签无文本): 返回空串（标签剔除后无内容，由调用方判 blank 跳过）")
  void shouldReturnEmptyWhenNoText() {
    assertEquals("", HtmlTextStripper.strip("<div></div>"));
  }
}
