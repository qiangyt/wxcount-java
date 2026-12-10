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

@DisplayName("ParserFactoryImpl（format × ParseMode 路由）")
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
  @DisplayName("pdf：FLAT→PdfBoxParser，HIERARCHICAL→EasyDocParser")
  void shouldRoutePdf() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    assertSame(pdfBoxParser, factory.flatParserFor("pdf"));
    assertSame(easyDocParser, factory.hierarchicalParserFor("pdf"));
  }

  @Test
  @DisplayName("md/markdown：FLAT/HIERARCHICAL 均→MarkdownParser")
  void shouldRouteMarkdown() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    assertSame(markdownParser, factory.flatParserFor("md"));
    assertSame(markdownParser, factory.hierarchicalParserFor("md"));
    assertSame(markdownParser, factory.flatParserFor("markdown"));
    assertSame(markdownParser, factory.hierarchicalParserFor("markdown"));
  }

  @Test
  @DisplayName("html/htm：FLAT→HtmlParser(FLAT)，HIERARCHICAL→HtmlParser(HIERARCHICAL)，靠 mode() 区分")
  void shouldRouteHtml() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    assertSame(htmlFlatParser, factory.flatParserFor("html"));
    assertSame(htmlHierarchicalParser, factory.hierarchicalParserFor("html"));
    assertSame(htmlFlatParser, factory.flatParserFor("htm"));
    assertSame(htmlHierarchicalParser, factory.hierarchicalParserFor("htm"));
  }

  @Test
  @DisplayName("txt：FLAT/HIERARCHICAL 均→TxtParser（退化扁平，同一实例）")
  void shouldRouteTxt() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    assertSame(txtParser, factory.flatParserFor("txt"));
    assertSame(txtParser, factory.hierarchicalParserFor("txt"));
  }

  @Test
  @DisplayName("format 大小写不敏感：PDF/Md/HTML 归一路由")
  void shouldNormalizeFormatCase() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    assertSame(pdfBoxParser, factory.flatParserFor("PDF"));
    assertSame(easyDocParser, factory.hierarchicalParserFor("PDF"));
    assertSame(markdownParser, factory.flatParserFor("Md"));
    assertSame(htmlFlatParser, factory.flatParserFor("HTML"));
  }

  @Test
  @DisplayName("不支持格式（docx/unknown）→ BadRequestException（fail-fast）")
  void shouldFailFastOnUnsupportedFormat() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    BadRequestException flatEx =
        assertThrows(BadRequestException.class, () -> factory.flatParserFor("docx"));
    assertTrue(flatEx.getMessage().contains("docx"), "错误信息含格式");

    assertThrows(BadRequestException.class, () -> factory.hierarchicalParserFor("unknown"));
  }

  @Test
  @DisplayName("null/空白 format → BadRequestException（fail-fast）")
  void shouldFailFastOnBlankFormat() {
    ParserFactoryImpl factory = new ParserFactoryImpl(allParsers());

    assertThrows(BadRequestException.class, () -> factory.flatParserFor(null));
    assertThrows(BadRequestException.class, () -> factory.flatParserFor("  "));
  }

  @Test
  @DisplayName("缺 parser 实例（bean 没注册）→ BadRequestException（装配错误不静默）")
  void shouldFailFastOnMissingParserInstance() {

    List<Parser> partial = new ArrayList<>(allParsers());
    partial.remove(easyDocParser);
    ParserFactoryImpl factory = new ParserFactoryImpl(partial);

    assertSame(pdfBoxParser, factory.flatParserFor("pdf"));

    BadRequestException ex =
        assertThrows(BadRequestException.class, () -> factory.hierarchicalParserFor("pdf"));
    assertTrue(ex.getMessage().contains("pdf"), "错误信息含格式");
  }

  @Test
  @DisplayName("缺 HtmlParser HIERARCHICAL 实例 → html HIERARCHICAL fail-fast")
  void shouldFailFastOnMissingHtmlHierarchicalInstance() {
    List<Parser> partial = new ArrayList<>(allParsers());
    partial.remove(htmlHierarchicalParser);
    ParserFactoryImpl factory = new ParserFactoryImpl(partial);

    assertSame(htmlFlatParser, factory.flatParserFor("html"));
    assertThrows(BadRequestException.class, () -> factory.hierarchicalParserFor("html"));
  }
}
