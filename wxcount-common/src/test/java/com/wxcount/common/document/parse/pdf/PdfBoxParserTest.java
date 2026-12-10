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

@DisplayName("PdfBoxParser（FLAT ParseIR：页容器 + 段落子节点）")
class PdfBoxParserTest {

  private final PdfBoxParser parser = new PdfBoxParser();

  @Test
  @DisplayName("单页单段：1 页容器 + 1 段落子节点，段落归属该页，pathInfo 空，blockType=TEXT")
  void shouldBuildPageContainerWithParagraphChildren() {
    InputStream pdf = new ByteArrayInputStream(buildSinglePagePdf("First paragraph"));

    ParseIR ir = parser.parse(pdf, "pdf");

    assertEquals(2, ir.nodes().size(), "1 页容器 + 1 段落 = 2 个 node");

    Node pageContainer = ir.nodes().get(0);
    assertEquals(-1, pageContainer.parentId(), "页容器 parentId=-1");
    assertEquals(BlockType.TEXT, pageContainer.blockType(), "页容器 blockType=TEXT");
    assertEquals("", pageContainer.text(), "页容器 text 应为空（容器只表达页结构）");
    assertEquals("", pageContainer.pathInfo().pathContext(), "页容器 pathContext 空");
    assertTrue(pageContainer.pathInfo().path().isEmpty(), "页容器 path 空");
    assertEquals(1, pageContainer.layoutBlocks().size(), "页容器单 layoutBlock");
    assertEquals(1, pageContainer.layoutBlocks().get(0).pageNumber(), "页容器 pageNo=1");
    assertEquals(0, pageContainer.layoutBlocks().get(0).coordinates().length, "页容器 coordinates 空");

    Node p1 = ir.nodes().get(1);
    assertEquals(pageContainer.id(), p1.parentId(), "段落挂到页容器");
    assertEquals(BlockType.TEXT, p1.blockType());
    assertTrue(p1.text().contains("First paragraph"), "段落文本");
    assertTrue(p1.pathInfo().path().isEmpty(), "段落 pathInfo 空");
    assertEquals(1, p1.layoutBlocks().get(0).pageNumber(), "段落属第 1 页");
  }

  @Test
  @DisplayName("段落切分：空行（\\n\\n）切段，单换行不切段，空白段过滤")
  void shouldSplitParagraphsOnBlankLine() {

    assertEquals(
        List.of("First paragraph", "Second paragraph"),
        PdfBoxParser.splitParagraphs("First paragraph\n\nSecond paragraph"),
        "空行（\\n\\n）切成两段");

    assertEquals(
        List.of("line one\nline two"),
        PdfBoxParser.splitParagraphs("line one\nline two"),
        "单换行不切段");

    assertEquals(
        List.of("aaa", "bbb"),
        PdfBoxParser.splitParagraphs("  aaa  \n   \n   bbb  "),
        "空行含空白切段且 trim");

    assertTrue(PdfBoxParser.splitParagraphs("   \n  ").isEmpty(), "全空白 → 空");
    assertTrue(PdfBoxParser.splitParagraphs(null).isEmpty(), "null → 空");
  }

  @Test
  @DisplayName("两页 PDF：2 页容器（pageNo 1/2），段落归属正确页，id 全局唯一自增")
  void shouldAssignParagraphsToCorrectPage() {
    InputStream pdf = new ByteArrayInputStream(buildTwoPagePdf("Page one text", "Page two text"));

    ParseIR ir = parser.parse(pdf, "pdf");

    assertEquals(4, ir.nodes().size(), "2 页容器 + 各 1 段落 = 4 个 node");

    Node page1 = ir.nodes().get(0);
    Node page1Para = ir.nodes().get(1);
    Node page2 = ir.nodes().get(2);
    Node page2Para = ir.nodes().get(3);

    assertEquals(-1, page1.parentId());
    assertEquals(1, page1.layoutBlocks().get(0).pageNumber());
    assertEquals(page1.id(), page1Para.parentId(), "页 1 段落挂到页 1 容器");
    assertTrue(page1Para.text().contains("Page one text"));
    assertEquals(1, page1Para.layoutBlocks().get(0).pageNumber());

    assertEquals(-1, page2.parentId());
    assertEquals(2, page2.layoutBlocks().get(0).pageNumber());
    assertEquals(page2.id(), page2Para.parentId(), "页 2 段落挂到页 2 容器");
    assertTrue(page2Para.text().contains("Page two text"));
    assertEquals(2, page2Para.layoutBlocks().get(0).pageNumber());

    Set<Integer> ids = new HashSet<>();
    for (Node n : ir.nodes()) {
      ids.add(n.id());
    }
    assertEquals(ir.nodes().size(), ids.size(), "node id 全局唯一");
  }

  @Test
  @DisplayName("markdown = 全文拼接（页间分隔），含两页文本")
  void shouldConcatenateMarkdown() {
    InputStream pdf = new ByteArrayInputStream(buildTwoPagePdf("Alpha page", "Beta page"));

    ParseIR ir = parser.parse(pdf, "pdf");

    assertTrue(ir.markdown().contains("Alpha page"), "markdown 含页 1 文本");
    assertTrue(ir.markdown().contains("Beta page"), "markdown 含页 2 文本");
  }

  @Test
  @DisplayName("损坏流 fail-fast：非 PDF 字节流抛 InternalErrorException（含 PDF 文本提取失败）")
  void shouldFailFastOnCorruptStream() {
    InputStream corrupt = new ByteArrayInputStream("not a pdf".getBytes());

    InternalErrorException ex =
        assertThrows(InternalErrorException.class, () -> parser.parse(corrupt, "pdf"));
    assertTrue(ex.getMessage().contains("PDF 文本提取失败"), "fail-fast 含「PDF 文本提取失败」");
  }

  @Test
  @DisplayName("readAllBytes：流抛 IOException → InternalErrorException（'PDF 文本提取失败'）")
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
        assertThrows(
            InternalErrorException.class, () -> PdfBoxParser.readAllBytes(brokenStream));
    assertTrue(ex.getMessage().contains("PDF 文本提取失败"), "msg 含语义「PDF 文本提取失败」");
  }

  @Test
  @DisplayName("readAllBytes：正常流 → 全量 byte[]")
  void readAllBytes_happyPath() {
    byte[] payload = "%PDF-1.4 hello".getBytes();
    InputStream in = new ByteArrayInputStream(payload);

    byte[] out = PdfBoxParser.readAllBytes(in);

    assertEquals(payload.length, out.length, "全量读出，字节长度一致");
    assertArrayEquals(payload, out, "字节内容完全一致");
  }

  private static byte[] buildSinglePagePdf(String text) {
    try (PDDocument doc = new PDDocument();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      doc.addPage(writePage(doc, text));
      doc.save(out);
      return out.toByteArray();
    } catch (Exception e) {
      throw new AssertionError("构建单页 PDF fixture 失败", e);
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
      throw new AssertionError("构建两页 PDF fixture 失败", e);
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
      assertTrue(stripper.getText(doc).contains(page1Text), "fixture 第 1 页应含文本");
      stripper.setStartPage(2);
      stripper.setEndPage(2);
      assertTrue(stripper.getText(doc).contains(page2Text), "fixture 第 2 页应含文本");
    }
  }
}
