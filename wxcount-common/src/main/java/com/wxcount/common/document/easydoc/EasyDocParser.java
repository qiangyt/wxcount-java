package com.wxcount.common.document.easydoc;

import com.wxcount.common.document.parse.Node;
import com.wxcount.common.document.parse.ParseIR;
import com.wxcount.common.document.parse.Parser;
import com.wxcount.common.document.parse.PathEntry;
import com.wxcount.common.document.parse.PathInfo;
import com.wxcount.common.json.JacksonHelper;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;

@Slf4j
public class EasyDocParser implements Parser {

  public static final long DEFAULT_POLL_INTERVAL_MILLIS = 4_000L;

  private final EasyDocClient client;
  private final EasyDocProperties props;
  private final long pollIntervalMillis;

  public EasyDocParser(EasyDocClient client, EasyDocProperties props) {
    this(client, props, DEFAULT_POLL_INTERVAL_MILLIS);
  }

  public EasyDocParser(EasyDocClient client, EasyDocProperties props, long pollIntervalMillis) {
    this.client = client;
    this.props = props;
    this.pollIntervalMillis = pollIntervalMillis;
  }

  @Override
  public ParseIR parse(InputStream in, String format) throws IOException {
    byte[] fileBytes = in.readAllBytes();

    String taskId = client.submit(fileBytes, "document." + format, props.getParseMode());

    JsonNode results = pollUntilDone(taskId);

    JsonNode first = results.path(0);
    String fileName = first.path("file_name").asString();
    String markdown =
        first.path("markdown").isMissingNode() ? null : first.path("markdown").asString();

    List<Node> nodes = new ArrayList<>();
    for (JsonNode nodeJson : first.path("nodes")) {
      String type = nodeJson.path("type").asString();
      if ("Header".equals(type) || "Footer".equals(type)) {
        continue;
      }
      nodes.add(JacksonHelper.from(nodeJson, Node.class));
    }

    ParseIR processed = postProcess(fileName, nodes, markdown);
    log.info(
        "[easydoc] parse 完成 format={}, nodes={}, markdownChars={}",
        format,
        processed.nodes().size(),
        processed.markdown() == null ? 0 : processed.markdown().length());
    return processed;
  }

  private JsonNode pollUntilDone(String taskId) {
    long deadlineNanos = System.nanoTime() + props.getTimeoutSeconds() * 1_000_000_000L;
    while (true) {
      EasyDocClient.EasyDocPollResult result = client.poll(taskId);
      String status = result.status();
      if ("SUCCESS".equals(status)) {
        return result.results();
      }
      if ("FAILED".equals(status)) {

        throw new EasyDocPermanentException("EasyDoc 服务端解析失败（status=FAILED），taskId=" + taskId);
      }

      if (System.nanoTime() >= deadlineNanos) {
        throw new EasyDocException(
            "EasyDoc 轮询超时（>" + props.getTimeoutSeconds() + "s），taskId=" + taskId);
      }
      sleepQuietly();
    }
  }

  private void sleepQuietly() {
    if (pollIntervalMillis <= 0) {
      return;
    }
    try {
      Thread.sleep(pollIntervalMillis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new EasyDocException("EasyDoc 轮询被中断", e);
    }
  }

  private static ParseIR postProcess(String fileName, List<Node> nodes, String markdown) {
    String rootTitle = stripExtension(fileName);
    PathEntry rootEntry = new PathEntry(-1, "Title", rootTitle);

    List<Node> newNodes = new ArrayList<>(nodes.size());
    for (Node node : nodes) {
      newNodes.add(rebuildWithRootPath(node, rootEntry));
    }
    return new ParseIR(fileName, newNodes, markdown);
  }

  private static Node rebuildWithRootPath(Node node, PathEntry rootEntry) {
    PathInfo oldPathInfo = node.pathInfo();
    List<PathEntry> newPath = new ArrayList<>();
    newPath.add(rootEntry);
    if (oldPathInfo != null && oldPathInfo.path() != null) {
      newPath.addAll(oldPathInfo.path());
    }
    String newPathContext = joinPathContext(newPath);
    PathInfo newPathInfo = new PathInfo(newPathContext, List.copyOf(newPath));

    return new Node(
        node.blockType(),
        node.text(),
        node.layoutBlocks(),
        node.id(),
        node.parentId(),
        newPathInfo,
        node.image(),
        node.vlmUnderstanding(),
        node.formula());
  }

  private static String joinPathContext(List<PathEntry> path) {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < path.size(); i++) {
      if (i > 0) {
        sb.append("//");
      }
      sb.append(path.get(i).title());
    }
    return sb.toString();
  }

  private static String stripExtension(String fileName) {
    if (fileName == null) {
      return "";
    }
    int dot = fileName.lastIndexOf('.');
    return dot > 0 ? fileName.substring(0, dot) : fileName;
  }
}
