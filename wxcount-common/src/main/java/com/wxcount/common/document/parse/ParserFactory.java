package com.wxcount.common.document.parse;

public interface ParserFactory {

  Parser flatParserFor(String format);

  Parser hierarchicalParserFor(String format);
}
