/*
 * Copyright (c) 2026 Yiting Qiang Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse;

import com.wxcount.common.document.easydoc.EasyDocParser;
import com.wxcount.common.document.parse.html.HtmlParser;
import com.wxcount.common.document.parse.markdown.MarkdownParser;
import com.wxcount.common.document.parse.pdf.PdfBoxParser;
import com.wxcount.common.document.parse.txt.TxtParser;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;
import java.util.List;
import java.util.Locale;

public class ParserFactoryImpl implements ParserFactory {

  private final PdfBoxParser pdfBoxParser;
  private final MarkdownParser markdownParser;
  private final TxtParser txtParser;
  private final HtmlParser htmlFlatParser;
  private final HtmlParser htmlHierarchicalParser;
  private final EasyDocParser easyDocParser;

  public ParserFactoryImpl(List<Parser> parsers) {
    PdfBoxParser pdf = null;
    MarkdownParser md = null;
    TxtParser txt = null;
    HtmlParser htmlFlat = null;
    HtmlParser htmlHier = null;
    EasyDocParser easyDoc = null;
    for (Parser parser : parsers) {
      if (parser instanceof PdfBoxParser p) {
        pdf = p;
      } else if (parser instanceof MarkdownParser m) {
        md = m;
      } else if (parser instanceof TxtParser t) {
        txt = t;
      } else if (parser instanceof HtmlParser h) {
        if (h.mode() == ParseMode.FLAT) {
          htmlFlat = h;
        } else {
          htmlHier = h;
        }
      } else if (parser instanceof EasyDocParser e) {
        easyDoc = e;
      }
    }
    this.pdfBoxParser = pdf;
    this.markdownParser = md;
    this.txtParser = txt;
    this.htmlFlatParser = htmlFlat;
    this.htmlHierarchicalParser = htmlHier;
    this.easyDocParser = easyDoc;
  }

  @Override
  public Parser flatParserFor(String format) {
    return switch (normalize(format)) {
      case "pdf" -> require(pdfBoxParser, "pdf", "FLAT");
      case "md", "markdown" -> require(markdownParser, format, "FLAT");
      case "html", "htm" -> require(htmlFlatParser, format, "FLAT");
      case "txt" -> require(txtParser, "txt", "FLAT");
      default -> throw unsupported(format);
    };
  }

  @Override
  public Parser hierarchicalParserFor(String format) {
    return switch (normalize(format)) {
      case "pdf" -> require(easyDocParser, "pdf", "HIERARCHICAL");
      case "md", "markdown" -> require(markdownParser, format, "HIERARCHICAL");
      case "html", "htm" -> require(htmlHierarchicalParser, format, "HIERARCHICAL");
      case "txt" -> require(txtParser, "txt", "HIERARCHICAL");
      default -> throw unsupported(format);
    };
  }

  private static String normalize(String format) {
    if (format == null || format.isBlank()) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT, "Document format must not be null/blank");
    }
    return format.trim().toLowerCase(Locale.ROOT);
  }

  private static Parser require(Parser parser, String format, String mode) {
    if (parser == null) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT,
          "Parser not registered (assembly error): format=" + format + ", mode=" + mode);
    }
    return parser;
  }

  private static BadRequestException unsupported(String format) {
    return new BadRequestException(
        SystemErrorCode.INVALID_ARGUMENT, "Unsupported document format: " + format);
  }
}
