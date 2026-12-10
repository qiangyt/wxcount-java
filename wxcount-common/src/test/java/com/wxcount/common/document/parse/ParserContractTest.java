/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse;

import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import com.wxcount.common.document.parse.ir.PathInfo;
import com.wxcount.common.exception.BadRequestException;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("Parser/ParserFactory interface contract")
class ParserContractTest {

  private static Parser stubParser(ParseIR result) {
    return (in, format) -> result;
  }

  private static ParseIR sampleIr() {
    Node root =
        new Node(
            BlockType.TITLE,
            "root",
            List.of(),
            1,
            -1,
            new PathInfo("", List.of()),
            null,
            null,
            null);
    return new ParseIR("f.pdf", List.of(root), "markdown");
  }

  @Test
  @DisplayName("Parser.parse(InputStream, format) -> ParseIR contract signature")
  void parser_parseContract() throws Exception {
    ParseIR expected = sampleIr();
    Parser parser = stubParser(expected);

    InputStream in = new ByteArrayInputStream("data".getBytes(StandardCharsets.UTF_8));
    ParseIR actual = parser.parse(in, "pdf");

    assertSame(expected, actual, "parse should return ParseIR");
    assertEquals("f.pdf", actual.fileName());
  }

  @Test
  @DisplayName("ParserFactory.flatParserFor/hierarchicalParserFor return corresponding Parser")
  void parserFactory_returnsParsers() {
    ParseIR flatIr = sampleIr();
    ParseIR hierIr = sampleIr();
    Parser flat = stubParser(flatIr);
    Parser hierarchical = stubParser(hierIr);

    ParserFactory factory =
        new ParserFactory() {
          @Override
          public Parser flatParserFor(String format) {
            if (!"pdf".equals(format)) {
              throw new BadRequestException(
                  com.wxcount.common.error.SystemErrorCode.INVALID_ARGUMENT,
                  "Unsupported document format: " + format);
            }
            return flat;
          }

          @Override
          public Parser hierarchicalParserFor(String format) {
            if (!"pdf".equals(format)) {
              throw new BadRequestException(
                  com.wxcount.common.error.SystemErrorCode.INVALID_ARGUMENT,
                  "Unsupported document format: " + format);
            }
            return hierarchical;
          }
        };

    assertSame(flat, factory.flatParserFor("pdf"));
    assertSame(hierarchical, factory.hierarchicalParserFor("pdf"));
    assertNotNull(factory.flatParserFor("pdf"));
  }

  @Test
  @DisplayName("ParserFactory unsupported format fail-fast throws (no fallback)")
  void parserFactory_unsupportedFormatThrows() {
    ParserFactory factory =
        new ParserFactory() {
          @Override
          public Parser flatParserFor(String format) {
            throw new BadRequestException(
                com.wxcount.common.error.SystemErrorCode.INVALID_ARGUMENT,
                "Unsupported document format: " + format);
          }

          @Override
          public Parser hierarchicalParserFor(String format) {
            throw new BadRequestException(
                com.wxcount.common.error.SystemErrorCode.INVALID_ARGUMENT,
                "Unsupported document format: " + format);
          }
        };

    assertThrows(BadRequestException.class, () -> factory.flatParserFor("docx"));
    assertThrows(BadRequestException.class, () -> factory.hierarchicalParserFor("docx"));
  }
}
