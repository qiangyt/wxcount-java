/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.easydoc;

import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import com.wxcount.common.document.parse.ir.PathEntry;
import com.wxcount.common.document.parse.ir.PathInfo;
import com.wxcount.common.json.JacksonHelper;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@DisplayName("EasyDocParser utility methods (sleep/postProcess/rebuild/join/strip)")
class EasyDocParserUtilsTest {

  @Nested
  @DisplayName(
      "stripExtension: strip file extension (design D9: root title = file name without extension)")
  class StripExtension {

    @Test
    @DisplayName("null -> empty string (D9 root title empty, path injection does not blow up)")
    void strip_null() {
      assertEquals("", EasyDocParser.stripExtension(null));
    }

    @Test
    @DisplayName("with extension -> strip extension ('env_cookbook.pdf' -> 'env_cookbook')")
    void strip_withExtension() {
      assertEquals("env_cookbook", EasyDocParser.stripExtension("env_cookbook.pdf"));
    }

    @Test
    @DisplayName("multiple extensions -> strip only the last one ('a.tar.gz' -> 'a.tar')")
    void strip_multipleExtensions() {
      assertEquals("a.tar", EasyDocParser.stripExtension("a.tar.gz"));
    }

    @Test
    @DisplayName("no extension -> returned as-is")
    void strip_noExtension() {
      assertEquals("README", EasyDocParser.stripExtension("README"));
    }

    @Test
    @DisplayName("leading dot only ('.gitignore' -> '.gitignore', leading dot not stripped)")
    void strip_dotFile() {
      assertEquals(".gitignore", EasyDocParser.stripExtension(".gitignore"));
    }

    @Test
    @DisplayName("empty string -> empty string (no IndexOOB)")
    void strip_empty() {
      assertEquals("", EasyDocParser.stripExtension(""));
    }
  }

  @Nested
  @DisplayName("joinPathContext: join PathEntry.title of the path array with '//' into pathContext")
  class JoinPathContext {

    @Test
    @DisplayName("empty path -> empty string")
    void join_empty() {
      assertEquals("", EasyDocParser.joinPathContext(List.of()));
    }

    @Test
    @DisplayName("single entry -> single title (no separator)")
    void join_single() {
      List<PathEntry> path = List.of(new PathEntry(1, "Title", "Root"));
      assertEquals("Root", EasyDocParser.joinPathContext(path));
    }

    @Test
    @DisplayName("multiple entries -> '//' separated ('A//B//C')")
    void join_multiple() {
      List<PathEntry> path =
          List.of(
              new PathEntry(1, "Title", "A"),
              new PathEntry(2, "Title", "B"),
              new PathEntry(3, "Title", "C"));
      assertEquals("A//B//C", EasyDocParser.joinPathContext(path));
    }

    @Test
    @DisplayName("title is null -> concatenates 'null' text (String.valueOf semantics, no NPE)")
    void join_nullTitle() {
      List<PathEntry> path =
          List.of(new PathEntry(1, "Title", "A"), new PathEntry(2, "Title", null));

      assertTrue(EasyDocParser.joinPathContext(path).contains("null"));
    }
  }

  @Nested
  @DisplayName(
      "rebuildWithRootPath: D9 steps 2/3 inject root entry + recompute pathContext (record immutable, rebuilt field by field)")
  class RebuildWithRootPath {

    @Test
    @DisplayName(
        "node original pathInfo == null -> only append root entry, pathContext = root title")
    void rebuild_nullPathInfo() {
      Node node = newNode(5, "body", null);
      PathEntry root = new PathEntry(-1, "Title", "doc");

      Node out = EasyDocParser.rebuildWithRootPath(node, root);

      assertEquals(1, out.pathInfo().path().size(), "new path should have only the root entry");
      assertEquals(root, out.pathInfo().path().get(0));
      assertEquals("doc", out.pathInfo().pathContext());
      assertNotSame(node, out, "record is immutable, must return a new object");
    }

    @Test
    @DisplayName(
        "node original pathInfo non-null -> root entry appended at head + pathContext recomputed")
    void rebuild_withExistingPath() {
      List<PathEntry> oldPath =
          List.of(new PathEntry(2, "Title", "B"), new PathEntry(3, "Title", "C"));
      PathInfo oldInfo = new PathInfo("B//C", oldPath);
      Node node = newNode(7, "child", oldInfo);
      PathEntry root = new PathEntry(-1, "Title", "doc");

      Node out = EasyDocParser.rebuildWithRootPath(node, root);

      assertEquals(3, out.pathInfo().path().size(), "should = old path length + root entry");
      assertEquals(root, out.pathInfo().path().get(0), "root entry appended at head");
      assertEquals(
          oldPath.get(0), out.pathInfo().path().get(1), "old path shifted back as a whole");
      assertEquals(oldPath.get(1), out.pathInfo().path().get(2));
      assertEquals("doc//B//C", out.pathInfo().pathContext(), "pathContext re-concatenated");
    }

    @Test
    @DisplayName("node original pathInfo.path == null -> only append root entry (no NPE)")
    void rebuild_nullPathList() {
      PathInfo oldInfo = new PathInfo("", null);
      Node node = newNode(5, "x", oldInfo);
      PathEntry root = new PathEntry(-1, "Title", "doc");

      Node out = EasyDocParser.rebuildWithRootPath(node, root);

      assertEquals(1, out.pathInfo().path().size());
      assertEquals("doc", out.pathInfo().pathContext());
    }

    @Test
    @DisplayName("other fields (blockType/text/id/parentId/...) preserved as-is")
    void rebuild_preservesOtherFields() {
      Node node =
          new Node(
              BlockType.FIGURE, "img-text", List.of(), 9, 1, null, List.of(), "vlm summary", null);
      PathEntry root = new PathEntry(-1, "Title", "doc");

      Node out = EasyDocParser.rebuildWithRootPath(node, root);

      assertEquals(BlockType.FIGURE, out.blockType(), "blockType preserved");
      assertEquals("img-text", out.text());
      assertEquals(9, out.id());
      assertEquals(1, out.parentId());
      assertNotNull(out.image(), "image field preserved");
      assertEquals("vlm summary", out.vlmUnderstanding());
      assertNull(out.formula());
    }
  }

  @Nested
  @DisplayName(
      "postProcess: D9 runs rebuildWithRootPath over all nodes in one pass + keeps fileName/markdown")
  class PostProcess {

    @Test
    @DisplayName(
        "empty nodes list -> returns ParseIR with only fileName/markdown, nodes stays empty")
    void post_empty() {
      ParseIR out = EasyDocParser.postProcess("env.pdf", List.of(), "# title");

      assertEquals("env.pdf", out.fileName());
      assertTrue(out.nodes().isEmpty());
      assertEquals("# title", out.markdown());
    }

    @Test
    @DisplayName(
        "multiple nodes + with pathInfo -> all rebuilt (root inserted at path head of every node + pathContext contains root)")
    void post_multipleNodesWithPath() {
      List<Node> source =
          List.of(
              newNode(5, "body1", new PathInfo("B", List.of(new PathEntry(2, "Title", "B")))),
              newNode(6, "body2", null));

      ParseIR out = EasyDocParser.postProcess("env.pdf", source, "# doc");

      assertEquals("env.pdf", out.fileName());
      assertEquals("# doc", out.markdown());
      assertEquals(2, out.nodes().size());

      Node n5 = out.nodes().get(0);
      assertEquals("env//B", n5.pathInfo().pathContext(), "node 1 = root//B");
      assertEquals(-1, n5.pathInfo().path().get(0).nodeId());
      assertEquals(2, n5.pathInfo().path().get(1).nodeId());

      Node n6 = out.nodes().get(1);
      assertEquals("env", n6.pathInfo().pathContext(), "node 2 (pathInfo==null) = root only");
    }

    @Test
    @DisplayName("markdown=null -> passed through as null (not replaced with \"\")")
    void post_nullMarkdown() {
      ParseIR out = EasyDocParser.postProcess("env.pdf", List.of(), null);

      assertNull(out.markdown());
    }

    @Test
    @DisplayName(
        "original nodes list elements are not mutated in place (immutable record derivation)")
    void post_doesNotMutateSourceList() {
      Node original = newNode(5, "x", null);
      List<Node> source = new ArrayList<>(List.of(original));
      int origId = original.id();

      ParseIR out = EasyDocParser.postProcess("env.pdf", source, "md");

      assertEquals(origId, original.id(), "original node.id unchanged");
      assertNull(original.pathInfo(), "original node.pathInfo unchanged");

      assertEquals(1, source.size(), "original list size unchanged");
      assertEquals(1, out.nodes().size());
    }
  }

  @Nested
  @DisplayName(
      "sleepQuietly: inject 0ms to avoid real sleep in the poll loop; interrupt restores flag + throws transient exception")
  class SleepQuietly {

    @Test
    @DisplayName(
        "pollIntervalMillis=0 -> no sleep, returns immediately (poll loop completes within 0+ms)")
    void sleep_zeroInterval_returnsImmediately() {
      EasyDocParser parser = newParser(0L);

      long startNanos = System.nanoTime();
      parser.sleepQuietly();
      long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000;

      assertTrue(
          elapsedMillis < 100,
          "0 interval should take near-zero time, measured=" + elapsedMillis + "ms");
    }

    @Test
    @DisplayName(
        "pollIntervalMillis<0 -> no sleep (<0 also takes the fast-path, same as default 0)")
    void sleep_negativeInterval_returnsImmediately() {
      EasyDocParser parser = newParser(-1L);

      long startNanos = System.nanoTime();
      parser.sleepQuietly();
      long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000;

      assertTrue(
          elapsedMillis < 100,
          "negative interval also takes the fast-path, measured=" + elapsedMillis + "ms");
    }

    @Test
    @DisplayName(
        "pollIntervalMillis>0 -> actually sleeps the given millis (verifies scheduling precision level, exactness not required)")
    void sleep_positiveInterval_actuallySleeps() throws InterruptedException {
      EasyDocParser parser = newParser(80L);

      long startNanos = System.nanoTime();
      parser.sleepQuietly();
      long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000;

      assertTrue(
          elapsedMillis >= 70 && elapsedMillis < 1000,
          "should sleep at least 70ms, measured=" + elapsedMillis + "ms");
    }

    @Test
    @DisplayName(
        "sleep after Thread.currentThread().interrupt() -> throws transient EasyDocException + restores interrupt flag")
    void sleep_interrupt_resetsFlagAndThrowsTransient() {
      EasyDocParser parser = newParser(10000L);
      Thread.currentThread().interrupt();

      try {

        EasyDocException e =
            assertThrows(
                EasyDocException.class,
                () -> {
                  parser.sleepQuietly();
                });
        assertFalse(
            e instanceof EasyDocPermanentException,
            "exception caused by interruption should be transient (not permanent)");
        assertFalse(e.isPermanent());
      } finally {

        Thread.interrupted();
      }
    }
  }

  private static Node newNode(int id, String text, PathInfo pathInfo) {
    return new Node(BlockType.TEXT, text, List.of(), id, -1, pathInfo, null, null, null);
  }

  private static EasyDocParser newParser(long pollIntervalMillis) {

    EasyDocClient fakeClient =
        new EasyDocClient(null, null) {
          @Override
          public String submit(byte[] fileBytes, String fileName, String mode) {
            fail("sleepQuietly test should not call submit");
            return null;
          }

          @Override
          public EasyDocPollResult poll(String taskId) {
            fail("sleepQuietly test should not call poll");
            return null;
          }
        };
    EasyDocProperties props = new EasyDocProperties();
    return new EasyDocParser(fakeClient, JacksonHelper.DEFAULT, props, pollIntervalMillis);
  }
}
