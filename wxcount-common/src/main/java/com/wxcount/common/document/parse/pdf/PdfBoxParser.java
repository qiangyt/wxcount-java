/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse.pdf;

import com.wxcount.common.document.parse.NodeIdCounter;
import com.wxcount.common.document.parse.Parser;
import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.LayoutBlock;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import com.wxcount.common.document.parse.ir.PathInfo;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.InternalErrorException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

public class PdfBoxParser implements Parser {

  private static final Pattern PARAGRAPH_SPLIT = Pattern.compile("\\s*\\n\\s*\\n+\\s*");

  private static final String PAGE_DELIMITER = "\n\n";

  @Override
  public ParseIR parse(InputStream in, String format) {
    byte[] bytes = readAllBytes(in);
    try (PDDocument document = Loader.loadPDF(bytes)) {
      return buildIr(document);
    } catch (IOException e) {

      throw new InternalErrorException(SystemErrorCode.IO_ERROR, "PDF text extraction failed", e);
    }
  }

  public static byte[] readAllBytes(InputStream in) {
    try {
      return in.readAllBytes();
    } catch (IOException e) {
      throw new InternalErrorException(SystemErrorCode.IO_ERROR, "PDF text extraction failed", e);
    }
  }

  public static ParseIR buildIr(PDDocument document) throws IOException {
    PDFTextStripper stripper = new PDFTextStripper();
    int pageCount = document.getNumberOfPages();
    List<Node> nodes = new ArrayList<>();
    List<String> pageTexts = new ArrayList<>(pageCount);
    NodeIdCounter ids = new NodeIdCounter();
    for (int pageNo = 1; pageNo <= pageCount; pageNo++) {
      stripper.setStartPage(pageNo);
      stripper.setEndPage(pageNo);
      String pageText = stripper.getText(document);
      pageTexts.add(pageText);

      Node pageContainer =
          new Node(
              BlockType.TEXT,
              "",
              List.of(emptyLayoutBlock(pageNo)),
              ids.next(),
              -1,
              emptyPathInfo(),
              null,
              null,
              null);
      nodes.add(pageContainer);

      for (String paragraph : splitParagraphs(pageText)) {
        nodes.add(
            new Node(
                BlockType.TEXT,
                paragraph,
                List.of(emptyLayoutBlock(pageNo)),
                ids.next(),
                pageContainer.id(),
                emptyPathInfo(),
                null,
                null,
                null));
      }
    }
    return new ParseIR(null, nodes, String.join(PAGE_DELIMITER, pageTexts));
  }

  public static List<String> splitParagraphs(String pageText) {
    List<String> paragraphs = new ArrayList<>();
    if (pageText == null || pageText.isBlank()) {
      return paragraphs;
    }
    for (String raw : PARAGRAPH_SPLIT.split(pageText)) {
      String paragraph = raw.trim();
      if (!paragraph.isEmpty()) {
        paragraphs.add(paragraph);
      }
    }
    return paragraphs;
  }

  public static PathInfo emptyPathInfo() {
    return new PathInfo("", List.of());
  }

  public static LayoutBlock emptyLayoutBlock(int pageNo) {
    return new LayoutBlock(pageNo, new double[0], "", 0, 0);
  }
}
