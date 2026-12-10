package com.wxcount.common.document.parse.html;

import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;
import org.jsoup.Jsoup;

public final class HtmlTextStripper {

  private HtmlTextStripper() {

  }

  public static String strip(String html) {
    if (html == null || html.isBlank()) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT,
          "HtmlTextStripper.strip 入参不能为 null/blank（调用方应先判 blank 跳过）");
    }
    return Jsoup.parse(html).text();
  }
}
