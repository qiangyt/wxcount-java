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

@DisplayName("EasyDocParser 工具方法（sleep/postProcess/rebuild/join/strip）")
class EasyDocParserUtilsTest {

  @Nested
  @DisplayName("stripExtension：去文件扩展名（设计 D9：根标题 = 文件名去扩展名）")
  class StripExtension {

    @Test
    @DisplayName("null → 空串（D9 根标题为空，path 注入时不崩）")
    void strip_null() {
      assertEquals("", EasyDocParser.stripExtension(null));
    }

    @Test
    @DisplayName("含扩展名 → 去扩展名（'env_cookbook.pdf' → 'env_cookbook'）")
    void strip_withExtension() {
      assertEquals("env_cookbook", EasyDocParser.stripExtension("env_cookbook.pdf"));
    }

    @Test
    @DisplayName("多扩展名 → 仅去最后一个（'a.tar.gz' → 'a.tar'）")
    void strip_multipleExtensions() {
      assertEquals("a.tar", EasyDocParser.stripExtension("a.tar.gz"));
    }

    @Test
    @DisplayName("无扩展名 → 原样返回")
    void strip_noExtension() {
      assertEquals("README", EasyDocParser.stripExtension("README"));
    }

    @Test
    @DisplayName("仅点开头（'.gitignore' → '.gitignore'，首点不切）")
    void strip_dotFile() {
      assertEquals(".gitignore", EasyDocParser.stripExtension(".gitignore"));
    }

    @Test
    @DisplayName("空串 → 空串（不 IndexOOB）")
    void strip_empty() {
      assertEquals("", EasyDocParser.stripExtension(""));
    }
  }

  @Nested
  @DisplayName("joinPathContext：path 数组各 PathEntry.title 用 '//' 拼接为 pathContext")
  class JoinPathContext {

    @Test
    @DisplayName("空 path → 空串")
    void join_empty() {
      assertEquals("", EasyDocParser.joinPathContext(List.of()));
    }

    @Test
    @DisplayName("单条 → 单条 title（无分隔符）")
    void join_single() {
      List<PathEntry> path = List.of(new PathEntry(1, "Title", "Root"));
      assertEquals("Root", EasyDocParser.joinPathContext(path));
    }

    @Test
    @DisplayName("多条 → '//' 分隔（'A//B//C'）")
    void join_multiple() {
      List<PathEntry> path =
          List.of(
              new PathEntry(1, "Title", "A"),
              new PathEntry(2, "Title", "B"),
              new PathEntry(3, "Title", "C"));
      assertEquals("A//B//C", EasyDocParser.joinPathContext(path));
    }

    @Test
    @DisplayName("title 为 null → 拼接 'null' 文本（String.valueOf 语义，不抛 NPE）")
    void join_nullTitle() {
      List<PathEntry> path =
          List.of(new PathEntry(1, "Title", "A"), new PathEntry(2, "Title", null));

      assertTrue(EasyDocParser.joinPathContext(path).contains("null"));
    }
  }

  @Nested
  @DisplayName("rebuildWithRootPath：D9②③ 注入根条目 + pathContext 重算（record 不可变，逐字段重建）")
  class RebuildWithRootPath {

    @Test
    @DisplayName("node 原 pathInfo == null → 仅追加根条目，pathContext = 根标题")
    void rebuild_nullPathInfo() {
      Node node = newNode(5, "body", null);
      PathEntry root = new PathEntry(-1, "Title", "doc");

      Node out = EasyDocParser.rebuildWithRootPath(node, root);

      assertEquals(1, out.pathInfo().path().size(), "新 path 应只有根条目");
      assertEquals(root, out.pathInfo().path().get(0));
      assertEquals("doc", out.pathInfo().pathContext());
      assertNotSame(node, out, "record 不可变，必须返回新对象");
    }

    @Test
    @DisplayName("node 原 pathInfo 非空 → 根条目追加在头部 + 重算 pathContext")
    void rebuild_withExistingPath() {
      List<PathEntry> oldPath =
          List.of(new PathEntry(2, "Title", "B"), new PathEntry(3, "Title", "C"));
      PathInfo oldInfo = new PathInfo("B//C", oldPath);
      Node node = newNode(7, "child", oldInfo);
      PathEntry root = new PathEntry(-1, "Title", "doc");

      Node out = EasyDocParser.rebuildWithRootPath(node, root);

      assertEquals(3, out.pathInfo().path().size(), "应 = 旧 path 长度 + 根条目");
      assertEquals(root, out.pathInfo().path().get(0), "根条目追加在头部");
      assertEquals(oldPath.get(0), out.pathInfo().path().get(1), "旧 path 整体后移");
      assertEquals(oldPath.get(1), out.pathInfo().path().get(2));
      assertEquals("doc//B//C", out.pathInfo().pathContext(), "pathContext 重新拼接");
    }

    @Test
    @DisplayName("node 原 pathInfo.path == null → 仅追加根条目（不 NPE）")
    void rebuild_nullPathList() {
      PathInfo oldInfo = new PathInfo("", null);
      Node node = newNode(5, "x", oldInfo);
      PathEntry root = new PathEntry(-1, "Title", "doc");

      Node out = EasyDocParser.rebuildWithRootPath(node, root);

      assertEquals(1, out.pathInfo().path().size());
      assertEquals("doc", out.pathInfo().pathContext());
    }

    @Test
    @DisplayName("其他字段（blockType/text/id/parentId/...）原样保留")
    void rebuild_preservesOtherFields() {
      Node node =
          new Node(
              BlockType.FIGURE,
              "img-text",
              List.of(),
              9,
              1,
              null,
              List.of(),
              "vlm summary",
              null);
      PathEntry root = new PathEntry(-1, "Title", "doc");

      Node out = EasyDocParser.rebuildWithRootPath(node, root);

      assertEquals(BlockType.FIGURE, out.blockType(), "blockType 保留");
      assertEquals("img-text", out.text());
      assertEquals(9, out.id());
      assertEquals(1, out.parentId());
      assertNotNull(out.image(), "image 字段保留");
      assertEquals("vlm summary", out.vlmUnderstanding());
      assertNull(out.formula());
    }
  }

  @Nested
  @DisplayName("postProcess：D9 一次性跑 rebuildWithRootPath 全节点 + 维持 fileName/markdown")
  class PostProcess {

    @Test
    @DisplayName("空 nodes 列表 → 返回仅含 fileName/markdown 的 ParseIR，nodes 保留为空")
    void post_empty() {
      ParseIR out = EasyDocParser.postProcess("env.pdf", List.of(), "# title");

      assertEquals("env.pdf", out.fileName());
      assertTrue(out.nodes().isEmpty());
      assertEquals("# title", out.markdown());
    }

    @Test
    @DisplayName("多节点 + 含 pathInfo → 全部重建（每个节点 path 头部插根 + pathContext 含根）")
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
      assertEquals("env//B", n5.pathInfo().pathContext(), "第 1 节点 = 根//B");
      assertEquals(-1, n5.pathInfo().path().get(0).nodeId());
      assertEquals(2, n5.pathInfo().path().get(1).nodeId());

      Node n6 = out.nodes().get(1);
      assertEquals("env", n6.pathInfo().pathContext(), "第 2 节点（pathInfo==null）= 根 only");
    }

    @Test
    @DisplayName("markdown=null → 透传 null（不替换为 \"\"）")
    void post_nullMarkdown() {
      ParseIR out = EasyDocParser.postProcess("env.pdf", List.of(), null);

      assertNull(out.markdown());
    }

    @Test
    @DisplayName("原 nodes 列表元素不会被原地修改（不可变 record 推导）")
    void post_doesNotMutateSourceList() {
      Node original = newNode(5, "x", null);
      List<Node> source = new ArrayList<>(List.of(original));
      int origId = original.id();

      ParseIR out = EasyDocParser.postProcess("env.pdf", source, "md");

      assertEquals(origId, original.id(), "原 node.id 不变");
      assertNull(original.pathInfo(), "原 node.pathInfo 不变");

      assertEquals(1, source.size(), "原 list 大小不变");
      assertEquals(1, out.nodes().size());
    }
  }

  @Nested
  @DisplayName("sleepQuietly：注入 0ms 在轮询循环中避免真睡；interrupt 恢复标志 + 抛瞬时异常")
  class SleepQuietly {

    @Test
    @DisplayName("pollIntervalMillis=0 → 不睡，立即返回（轮询循环 0+ms 内完成）")
    void sleep_zeroInterval_returnsImmediately() {
      EasyDocParser parser = newParser(0L);

      long startNanos = System.nanoTime();
      parser.sleepQuietly();
      long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000;

      assertTrue(elapsedMillis < 100, "0 间隔应近零耗时，实测=" + elapsedMillis + "ms");
    }

    @Test
    @DisplayName("pollIntervalMillis<0 → 不睡（<0 也走 fast-path，与 default 0 一致）")
    void sleep_negativeInterval_returnsImmediately() {
      EasyDocParser parser = newParser(-1L);

      long startNanos = System.nanoTime();
      parser.sleepQuietly();
      long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000;

      assertTrue(elapsedMillis < 100, "负数间隔也走 fast-path，实测=" + elapsedMillis + "ms");
    }

    @Test
    @DisplayName("pollIntervalMillis>0 → 真睡指定毫秒（验证调度精度级别，不要求精确）")
    void sleep_positiveInterval_actuallySleeps() throws InterruptedException {
      EasyDocParser parser = newParser(80L);

      long startNanos = System.nanoTime();
      parser.sleepQuietly();
      long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000;

      assertTrue(
          elapsedMillis >= 70 && elapsedMillis < 1000,
          "应至少睡 70ms，实测=" + elapsedMillis + "ms");
    }

    @Test
    @DisplayName("Thread.currentThread().interrupt() 后 sleep → 抛瞬时 EasyDocException + 恢复 interrupt flag")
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
            e instanceof EasyDocPermanentException, "中断导致的异常应是瞬时（非永久）");
        assertFalse(e.isPermanent());
      } finally {

        Thread.interrupted();
      }
    }
  }

  private static Node newNode(int id, String text, PathInfo pathInfo) {
    return new Node(
        BlockType.TEXT,
        text,
        List.of(),
        id,
        -1,
        pathInfo,
        null,
        null,
        null);
  }

  private static EasyDocParser newParser(long pollIntervalMillis) {

    EasyDocClient fakeClient =
        new EasyDocClient(null, null) {
          @Override
          public String submit(byte[] fileBytes, String fileName, String mode) {
            fail("sleepQuietly 测试不应调 submit");
            return null;
          }

          @Override
          public EasyDocPollResult poll(String taskId) {
            fail("sleepQuietly 测试不应调 poll");
            return null;
          }
        };
    EasyDocProperties props = new EasyDocProperties();
    return new EasyDocParser(
        fakeClient, JacksonHelper.DEFAULT, props, pollIntervalMillis);
  }
}
