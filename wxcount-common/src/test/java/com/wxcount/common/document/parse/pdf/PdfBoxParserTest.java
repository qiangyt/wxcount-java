/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse.pdf;

import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import com.wxcount.common.exception.InternalErrorException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("PdfBoxParser (FLAT ParseIR: page container + paragraph child nodes)")
class PdfBoxParserTest {

  private final PdfBoxParser parser = new PdfBoxParser();

  @Test
  @DisplayName(
      "single page single paragraph: 1 page container + 1 paragraph child node, paragraph belongs to that page, pathInfo empty, blockType=TEXT")
  void shouldBuildPageContainerWithParagraphChildren() {
    InputStream pdf = new ByteArrayInputStream(buildSinglePagePdf("First paragraph"));

    ParseIR ir = parser.parse(pdf, "pdf");

    assertEquals(2, ir.nodes().size(), "1 page container + 1 paragraph = 2 nodes");

    Node pageContainer = ir.nodes().get(0);
    assertEquals(-1, pageContainer.parentId(), "page container parentId=-1");
    assertEquals(BlockType.TEXT, pageContainer.blockType(), "page container blockType=TEXT");
    assertEquals(
        "",
        pageContainer.text(),
        "page container text should be empty (container only expresses page structure)");
    assertEquals("", pageContainer.pathInfo().pathContext(), "page container pathContext empty");
    assertTrue(pageContainer.pathInfo().path().isEmpty(), "page container path empty");
    assertEquals(1, pageContainer.layoutBlocks().size(), "page container single layoutBlock");
    assertEquals(1, pageContainer.layoutBlocks().get(0).pageNumber(), "page container pageNo=1");
    assertEquals(
        0,
        pageContainer.layoutBlocks().get(0).coordinates().length,
        "page container coordinates empty");

    Node p1 = ir.nodes().get(1);
    assertEquals(pageContainer.id(), p1.parentId(), "paragraph attached to page container");
    assertEquals(BlockType.TEXT, p1.blockType());
    assertTrue(p1.text().contains("First paragraph"), "paragraph text");
    assertTrue(p1.pathInfo().path().isEmpty(), "paragraph pathInfo empty");
    assertEquals(1, p1.layoutBlocks().get(0).pageNumber(), "paragraph belongs to page 1");
  }

  @Test
  @DisplayName(
      "paragraph splitting: blank line (\\n\\n) splits, single newline does not split, blank segments filtered")
  void shouldSplitParagraphsOnBlankLine() {

    assertEquals(
        List.of("First paragraph", "Second paragraph"),
        PdfBoxParser.splitParagraphs("First paragraph\n\nSecond paragraph"),
        "blank line (\\n\\n) splits into two segments");

    assertEquals(
        List.of("line one\nline two"),
        PdfBoxParser.splitParagraphs("line one\nline two"),
        "single newline does not split");

    assertEquals(
        List.of("aaa", "bbb"),
        PdfBoxParser.splitParagraphs("  aaa  \n   \n   bbb  "),
        "blank line containing whitespace splits and trims");

    assertTrue(PdfBoxParser.splitParagraphs("   \n  ").isEmpty(), "all whitespace -> empty");
    assertTrue(PdfBoxParser.splitParagraphs(null).isEmpty(), "null -> empty");
  }

  @Test
  @DisplayName(
      "two-page PDF: 2 page containers (pageNo 1/2), paragraphs belong to correct page, id globally unique auto-increment")
  void shouldAssignParagraphsToCorrectPage() {
    InputStream pdf = new ByteArrayInputStream(buildTwoPagePdf("Page one text", "Page two text"));

    ParseIR ir = parser.parse(pdf, "pdf");

    assertEquals(4, ir.nodes().size(), "2 page containers + 1 paragraph each = 4 nodes");

    Node page1 = ir.nodes().get(0);
    Node page1Para = ir.nodes().get(1);
    Node page2 = ir.nodes().get(2);
    Node page2Para = ir.nodes().get(3);

    assertEquals(-1, page1.parentId());
    assertEquals(1, page1.layoutBlocks().get(0).pageNumber());
    assertEquals(page1.id(), page1Para.parentId(), "page 1 paragraph attached to page 1 container");
    assertTrue(page1Para.text().contains("Page one text"));
    assertEquals(1, page1Para.layoutBlocks().get(0).pageNumber());

    assertEquals(-1, page2.parentId());
    assertEquals(2, page2.layoutBlocks().get(0).pageNumber());
    assertEquals(page2.id(), page2Para.parentId(), "page 2 paragraph attached to page 2 container");
    assertTrue(page2Para.text().contains("Page two text"));
    assertEquals(2, page2Para.layoutBlocks().get(0).pageNumber());

    Set<Integer> ids = new HashSet<>();
    for (Node n : ir.nodes()) {
      ids.add(n.id());
    }
    assertEquals(ir.nodes().size(), ids.size(), "node id globally unique");
  }

  @Test
  @DisplayName("markdown = full text concatenation (page separator), contains both pages' text")
  void shouldConcatenateMarkdown() {
    InputStream pdf = new ByteArrayInputStream(buildTwoPagePdf("Alpha page", "Beta page"));

    ParseIR ir = parser.parse(pdf, "pdf");

    assertTrue(ir.markdown().contains("Alpha page"), "markdown contains page 1 text");
    assertTrue(ir.markdown().contains("Beta page"), "markdown contains page 2 text");
  }

  @Test
  @DisplayName(
      "corrupt stream fail-fast: non-PDF byte stream throws InternalErrorException (contains PDF text extraction failed)")
  void shouldFailFastOnCorruptStream() {
    InputStream corrupt = new ByteArrayInputStream("not a pdf".getBytes());

    InternalErrorException ex =
        assertThrows(InternalErrorException.class, () -> parser.parse(corrupt, "pdf"));
    assertTrue(
        ex.getMessage().contains("PDF text extraction failed"),
        "fail-fast contains 'PDF text extraction failed'");
  }

  @Test
  @DisplayName(
      "readAllBytes: stream throws IOException -> InternalErrorException ('PDF text extraction failed')")
  void readAllBytes_ioExceptionWrappedAsInternal() {
    InputStream brokenStream =
        new InputStream() {
          @Override
          public int read() throws IOException {
            throw new IOException("broken stream for test");
          }

          @Override
          public int read(byte[] b, int off, int len) throws IOException {
            throw new IOException("broken stream for test");
          }
        };

    InternalErrorException ex =
        assertThrows(InternalErrorException.class, () -> PdfBoxParser.readAllBytes(brokenStream));
    assertTrue(
        ex.getMessage().contains("PDF text extraction failed"),
        "msg contains semantics 'PDF text extraction failed'");
  }

  @Test
  @DisplayName("readAllBytes: normal stream -> full byte[]")
  void readAllBytes_happyPath() {
    byte[] payload = "%PDF-1.4 hello".getBytes();
    InputStream in = new ByteArrayInputStream(payload);

    byte[] out = PdfBoxParser.readAllBytes(in);

    assertEquals(payload.length, out.length, "read fully, byte length consistent");
    assertArrayEquals(payload, out, "byte content fully identical");
  }

  private static byte[] buildSinglePagePdf(String text) {
    try (PDDocument doc = new PDDocument();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      doc.addPage(writePage(doc, text));
      doc.save(out);
      return out.toByteArray();
    } catch (Exception e) {
      throw new AssertionError("failed to build single-page PDF fixture", e);
    }
  }

  private static byte[] buildTwoPagePdf(String page1Text, String page2Text) {
    try (PDDocument doc = new PDDocument();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      doc.addPage(writePage(doc, page1Text));
      doc.addPage(writePage(doc, page2Text));
      doc.save(out);
      byte[] bytes = out.toByteArray();

      verifyTwoPages(bytes, page1Text, page2Text);
      return bytes;
    } catch (Exception e) {
      throw new AssertionError("failed to build two-page PDF fixture", e);
    }
  }

  private static PDPage writePage(PDDocument doc, String text) throws Exception {
    PDPage page = new PDPage(PDRectangle.A4);
    try (PDPageContentStream stream = new PDPageContentStream(doc, page)) {
      stream.beginText();
      stream.setFont(new PDType1Font(FontName.HELVETICA), 12);
      stream.newLineAtOffset(50, 700);
      stream.showText(text);
      stream.endText();
    }
    return page;
  }

  private static void verifyTwoPages(byte[] bytes, String page1Text, String page2Text)
      throws Exception {
    try (PDDocument doc = Loader.loadPDF(bytes)) {
      PDFTextStripper stripper = new PDFTextStripper();
      stripper.setStartPage(1);
      stripper.setEndPage(1);
      assertTrue(stripper.getText(doc).contains(page1Text), "fixture page 1 should contain text");
      stripper.setStartPage(2);
      stripper.setEndPage(2);
      assertTrue(stripper.getText(doc).contains(page2Text), "fixture page 2 should contain text");
    }
  }
}
