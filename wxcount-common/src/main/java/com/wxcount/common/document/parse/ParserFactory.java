/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse;

public interface ParserFactory {

  Parser flatParserFor(String format);

  Parser hierarchicalParserFor(String format);
}
