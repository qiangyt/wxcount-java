/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MarkdownHelper {

  private MarkdownHelper() {}

  private static final Pattern CODE_BLOCK_PATTERN =
      Pattern.compile("```(?:\\S+\\n)?(.*?)```", Pattern.DOTALL);

  public static String extractCodeBlock(String markdown) {
    Matcher matcher = CODE_BLOCK_PATTERN.matcher(markdown);

    if (matcher.find()) {
      return matcher.group(1).trim();
    }

    return markdown;
  }
}
