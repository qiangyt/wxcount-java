package com.wxcount.common.document.easydoc;

import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import com.wxcount.common.document.parse.ir.PathEntry;
import com.wxcount.common.json.JacksonHelper;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DisplayName("EasyDocParser D9 后处理")
class EasyDocParserD9Test {

  private static JsonNode sampleResults;

  private EasyDocParser parser;

  @BeforeEach
  void setUp() throws Exception {
    if (sampleResults == null) {
      try (InputStream in =
          EasyDocParserD9Test.class.getResourceAsStream("/parse/easydoc-sample-output.json")) {
        assertNotNull(in, "测试 fixture 应在 classpath");
        sampleResults =
            JacksonHelper.readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                .path("data")
                .path("results");
      }
    }
    EasyDocProperties props = new EasyDocProperties();
    props.setParseMode("pro");
    props.setTimeoutSeconds(300);
    parser =
        new EasyDocParser(new SuccessFakeClient(sampleResults), JacksonHelper.DEFAULT, props, 0L);
  }

  @Test
  @DisplayName("真实样本：根 Title node（id=1）pathContext 由空串注入为 \"env_cookbook\"，path 开头插根条目")
  void realSample_rootPathContextInjected() throws Exception {
    ParseIR ir =
        parser.parse(new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), "pdf");

    Node root = nodeById(ir, 1);

    assertEquals("env_cookbook", root.pathInfo().pathContext(), "根 node pathContext 应注入文档名");

    assertEquals(1, root.pathInfo().path().size());
    assertEquals(new PathEntry(-1, "Title", "env_cookbook"), root.pathInfo().path().get(0));
  }

  @Test
  @DisplayName("真实样本：嵌套 node（id=4）path 开头插根条目，pathContext 前缀加文档名")
  void realSample_nestedNodePathPrefixed() throws Exception {
    ParseIR ir =
        parser.parse(new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), "pdf");

    Node nested = nodeById(ir, 4);

    List<PathEntry> path = nested.pathInfo().path();
    assertEquals(2, path.size(), "注入后 path 应含根条目 + 原父链");
    assertEquals(new PathEntry(-1, "Title", "env_cookbook"), path.get(0), "path[0] 应为文档根");
    assertEquals(new PathEntry(2, "Title", "部署拓扑"), path.get(1), "path[1] 应为原父 Title");

    assertEquals("env_cookbook//部署拓扑", nested.pathInfo().pathContext());
  }

  @Test
  @DisplayName("真实样本：所有保留 node 的 path[0] 都是文档根条目")
  void realSample_allNodesHaveRootEntry() throws Exception {
    ParseIR ir =
        parser.parse(new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), "pdf");

    assertEquals(101, ir.nodes().size(), "真实样本无 Header/Footer，不过滤");
    for (Node n : ir.nodes()) {
      assertNotNull(n.pathInfo(), "id=" + n.id() + " pathInfo 不应为 null");
      assertFalse(n.pathInfo().path().isEmpty(), "id=" + n.id() + " path 应含根条目");
      assertEquals(
          new PathEntry(-1, "Title", "env_cookbook"),
          n.pathInfo().path().get(0),
          "id=" + n.id() + " path[0] 应为文档根条目");
    }
  }

  @Test
  @DisplayName("构造样本：Header/Footer node 被过滤，保留 node 正常注入根标题")
  void constructed_headerFooterFiltered() throws Exception {
    String json =
        "{\"file_name\":\"doc.pdf\",\"markdown\":\"# d\",\"nodes\":["
            + "{\"type\":\"Header\",\"text\":\"页眉\",\"composing_blocks\":[],\"id\":1,\"parent_id\":-1,"
            + "\"path_info\":{\"path_context\":\"\",\"path\":[]}},"
            + "{\"type\":\"Title\",\"text\":\"正文标题\",\"composing_blocks\":[],\"id\":2,\"parent_id\":-1,"
            + "\"path_info\":{\"path_context\":\"\",\"path\":[]}},"
            + "{\"type\":\"Footer\",\"text\":\"页脚\",\"composing_blocks\":[],\"id\":3,\"parent_id\":-1,"
            + "\"path_info\":{\"path_context\":\"\",\"path\":[]}}"
            + "]}";
    JsonNode results = JacksonHelper.readTree("[" + json + "]");
    EasyDocProperties props = new EasyDocProperties();
    props.setParseMode("pro");
    EasyDocParser p =
        new EasyDocParser(new SuccessFakeClient(results), JacksonHelper.DEFAULT, props, 0L);

    ParseIR ir = p.parse(new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), "pdf");

    assertEquals(1, ir.nodes().size(), "Header/Footer 应被过滤");
    Node kept = ir.nodes().get(0);
    assertEquals(BlockType.TITLE, kept.blockType());
    assertEquals(2, kept.id());

    assertEquals(new PathEntry(-1, "Title", "doc"), kept.pathInfo().path().get(0));
    assertEquals("doc", kept.pathInfo().pathContext());
  }

  private static Node nodeById(ParseIR ir, int id) {
    for (Node n : ir.nodes()) {
      if (n.id() == id) {
        return n;
      }
    }
    throw new IllegalStateException("ParseIR 中找不到 id=" + id + " 的 node");
  }

  static final class SuccessFakeClient extends EasyDocParserTest.FakeEasyDocClient {
    SuccessFakeClient(JsonNode results) {
      super(results);
    }

    @Override
    public EasyDocPollResult poll(String taskId) {
      return new EasyDocPollResult("SUCCESS", successResults());
    }
  }
}
