/*
 * Copyright (c) 2026 Yiting Qiang Qiang
 * SPDX-License-Identifier: MIT
 */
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
          "HtmlTextStripper.strip argument must not be null/blank (caller should skip blank input first)");
    }
    return Jsoup.parse(html).text();
  }
}
