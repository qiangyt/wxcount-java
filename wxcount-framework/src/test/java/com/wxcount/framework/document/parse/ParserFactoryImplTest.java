/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.parse;

import com.wxcount.common.document.easydoc.EasyDocClient;
import com.wxcount.common.document.easydoc.EasyDocParser;
import com.wxcount.common.document.easydoc.EasyDocProperties;
import com.wxcount.common.document.parse.ParseMode;
import com.wxcount.common.document.parse.Parser;
import com.wxcount.common.document.parse.ParserFactoryImpl;
import com.wxcount.common.document.parse.html.HtmlParser;
import com.wxcount.common.document.parse.markdown.MarkdownParser;
import com.wxcount.common.document.parse.pdf.PdfBoxParser;
import com.wxcount.common.document.parse.txt.TxtParser;
import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.json.JacksonHelper;
import java.util.ArrayList;
import java.util.List;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("ParserFactoryImpl (format × ParseMode routing)")
class ParserFactoryImplTest {

  private final PdfBoxParser pdfBoxParser = new PdfBoxParser();
  private final MarkdownParser markdownParser = new MarkdownParser();
  private final TxtParser txtParser = new TxtParser();
  private final HtmlParser htmlFlatParser = new HtmlParser(ParseMode.FLAT);
  private final HtmlParser htmlHierarchicalParser = new HtmlParser(ParseMode.HIERARCHICAL);
  private final EasyDocParser easyDocParser = newEasyDocParser();

  private static EasyDocParser newEasyDocParser() {
    EasyDocProperties props = new EasyDocProperties();
    EasyDocClient client = new EasyDocClient(HttpClients.createDefault(), props);
    return new EasyDocParser(client, JacksonHelper.DEFAULT, props, 0L);
  }

  private List<Parser> allParsers() {
    return List.of(
        pdfBoxParser,
        markdownParser,
        txtParser,
        htmlFlatParser,
        htmlHierarchicalParser,
        easyDocParser);
  }

  @Test
  @DisplayName("pdf: FLAT→PdfBoxParser, HIERARCHICAL→EasyDocParser")
  void shouldRoutePdf() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    assertSame(pdfBoxParser, factory.flatParserFor("pdf"));
    assertSame(easyDocParser, factory.hierarchicalParserFor("pdf"));
  }

  @Test
  @DisplayName("md/markdown: both FLAT/HIERARCHICAL → MarkdownParser")
  void shouldRouteMarkdown() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    assertSame(markdownParser, factory.flatParserFor("md"));
    assertSame(markdownParser, factory.hierarchicalParserFor("md"));
    assertSame(markdownParser, factory.flatParserFor("markdown"));
    assertSame(markdownParser, factory.hierarchicalParserFor("markdown"));
  }

  @Test
  @DisplayName(
      "html/htm: FLAT→HtmlParser(FLAT), HIERARCHICAL→HtmlParser(HIERARCHICAL), distinguished by mode()")
  void shouldRouteHtml() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    assertSame(htmlFlatParser, factory.flatParserFor("html"));
    assertSame(htmlHierarchicalParser, factory.hierarchicalParserFor("html"));
    assertSame(htmlFlatParser, factory.flatParserFor("htm"));
    assertSame(htmlHierarchicalParser, factory.hierarchicalParserFor("htm"));
  }

  @Test
  @DisplayName("txt: both FLAT/HIERARCHICAL → TxtParser (degenerate flat, same instance)")
  void shouldRouteTxt() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    assertSame(txtParser, factory.flatParserFor("txt"));
    assertSame(txtParser, factory.hierarchicalParserFor("txt"));
  }

  @Test
  @DisplayName("format is case-insensitive: PDF/Md/HTML normalized routing")
  void shouldNormalizeFormatCase() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    assertSame(pdfBoxParser, factory.flatParserFor("PDF"));
    assertSame(easyDocParser, factory.hierarchicalParserFor("PDF"));
    assertSame(markdownParser, factory.flatParserFor("Md"));
    assertSame(htmlFlatParser, factory.flatParserFor("HTML"));
  }

  @Test
  @DisplayName("unsupported formats (docx/unknown) → BadRequestException (fail-fast)")
  void shouldFailFastOnUnsupportedFormat() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    BadRequestException flatEx =
        assertThrows(BadRequestException.class, () -> factory.flatParserFor("docx"));
    assertTrue(flatEx.getMessage().contains("docx"), "error message should contain the format");

    assertThrows(BadRequestException.class, () -> factory.hierarchicalParserFor("unknown"));
  }

  @Test
  @DisplayName("null/blank format → BadRequestException (fail-fast)")
  void shouldFailFastOnBlankFormat() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    assertThrows(BadRequestException.class, () -> factory.flatParserFor(null));
    assertThrows(BadRequestException.class, () -> factory.flatParserFor("  "));
  }

  @Test
  @DisplayName(
      "missing parser instance (bean not registered) → BadRequestException (assembly errors are not silent)")
  void shouldFailFastOnMissingParserInstance() {

    List<Parser> partial = new ArrayList<>(allParsers());
    partial.remove(easyDocParser);
    ParserFactoryImpl factory = new ParserFactoryImpl(partial);

    assertSame(pdfBoxParser, factory.flatParserFor("pdf"));

    BadRequestException ex =
        assertThrows(BadRequestException.class, () -> factory.hierarchicalParserFor("pdf"));
    assertTrue(ex.getMessage().contains("pdf"), "error message should contain the format");
  }

  @Test
  @DisplayName("missing HtmlParser HIERARCHICAL instance → html HIERARCHICAL fail-fast")
  void shouldFailFastOnMissingHtmlHierarchicalInstance() {
    List<Parser> partial = new ArrayList<>(allParsers());
    partial.remove(htmlHierarchicalParser);
    ParserFactoryImpl factory = new ParserFactoryImpl(partial);

    assertSame(htmlFlatParser, factory.flatParserFor("html"));
    assertThrows(BadRequestException.class, () -> factory.hierarchicalParserFor("html"));
  }
}
