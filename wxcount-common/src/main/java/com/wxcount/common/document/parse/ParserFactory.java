/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse;

public interface ParserFactory {

  Parser flatParserFor(String format);

  Parser hierarchicalParserFor(String format);
}
