/*
 * Copyright (c) 2026 Yiting Qiang Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse.html;

import com.wxcount.common.document.parse.NodeIdCounter;
import com.wxcount.common.document.parse.ParseMode;
import com.wxcount.common.document.parse.Parser;
import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import com.wxcount.common.document.parse.ir.PathEntry;
import com.wxcount.common.document.parse.ir.PathInfo;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

public class HtmlParser implements Parser {

  private static final String PATH_DELIMITER = "//";

  private static final Set<String> HEADING_TAGS = Set.of("h1", "h2", "h3", "h4", "h5", "h6");

  private static final Set<String> FLAT_BLOCK_TAGS =
      Set.of(
          "p",
          "div",
          "section",
          "article",
          "header",
          "footer",
          "aside",
          "main",
          "nav",
          "blockquote",
          "pre",
          "table",
          "ul",
          "ol",
          "li",
          "h1",
          "h2",
          "h3",
          "h4",
          "h5",
          "h6",
          "br");

  private final ParseMode mode;

  public HtmlParser(ParseMode mode) {
    if (mode == null) {
      throw new BadRequestException(SystemErrorCode.INVALID_ARGUMENT, "ParseMode must not be null");
    }
    this.mode = mode;
  }

  public ParseMode mode() {
    return mode;
  }

  @Override
  public ParseIR parse(InputStream in, String format) throws IOException {
    String html = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    Document doc = Jsoup.parse(html);
    Element body = doc.body();
    if (mode == ParseMode.FLAT) {
      return parseFlat(body);
    }
    return parseHierarchical(body);
  }

  public static ParseIR parseFlat(Element body) {
    List<Node> nodes = new ArrayList<>();
    NodeIdCounter ids = new NodeIdCounter();
    StringBuilder markdown = new StringBuilder();
    collectFlatBlocks(body, nodes, ids, markdown);
    return new ParseIR(null, nodes, markdown.toString());
  }

  public static void collectFlatBlocks(
      Element element, List<Node> nodes, NodeIdCounter ids, StringBuilder markdown) {
    for (Element child : element.children()) {
      String tag = child.tagName();
      if (!FLAT_BLOCK_TAGS.contains(tag)) {

        collectFlatBlocks(child, nodes, ids, markdown);
        continue;
      }
      String text = child.text().trim();
      if (text.isEmpty()) {
        continue;
      }
      nodes.add(
          new Node(
              BlockType.TEXT, text, List.of(), ids.next(), -1, emptyPathInfo(), null, null, null));
      appendMarkdown(markdown, text);

    }
  }

  public static ParseIR parseHierarchical(Element body) {
    List<Node> nodes = new ArrayList<>();
    NodeIdCounter ids = new NodeIdCounter();
    Deque<TitleFrame> titleStack = new ArrayDeque<>();
    StringBuilder markdown = new StringBuilder();
    collectHierarchical(body, nodes, ids, titleStack, markdown);
    return new ParseIR(null, nodes, markdown.toString());
  }

  public static void collectHierarchical(
      Element element,
      List<Node> nodes,
      NodeIdCounter ids,
      Deque<TitleFrame> titleStack,
      StringBuilder markdown) {
    for (Element child : element.children()) {
      String tag = child.tagName();
      if (HEADING_TAGS.contains(tag)) {
        int level = Integer.parseInt(tag.substring(1));
        String title = child.text().trim();

        while (!titleStack.isEmpty() && titleStack.peek().level() >= level) {
          titleStack.pop();
        }
        Node titleNode =
            new Node(
                BlockType.TITLE,
                title,
                List.of(),
                ids.next(),
                currentParentId(titleStack),
                buildPathInfo(titleStack),
                null,
                null,
                null);
        nodes.add(titleNode);
        titleStack.push(new TitleFrame(level, titleNode.id(), title));
        appendMarkdown(markdown, title);
        continue;
      }
      switch (tag) {
        case "table" -> {

          String tableHtml = child.outerHtml();
          nodes.add(
              new Node(
                  BlockType.TABLE,
                  tableHtml,
                  List.of(),
                  ids.next(),
                  currentParentId(titleStack),
                  buildPathInfo(titleStack),
                  null,
                  null,
                  null));
          appendMarkdown(markdown, child.text().trim());
        }
        case "ul", "ol" -> {

          for (Element li : child.children()) {
            if (!"li".equals(li.tagName())) {
              continue;
            }
            String itemText = li.text().trim();
            nodes.add(
                new Node(
                    BlockType.LIST_ITEM,
                    itemText,
                    List.of(),
                    ids.next(),
                    currentParentId(titleStack),
                    buildPathInfo(titleStack),
                    null,
                    null,
                    null));
            appendMarkdown(markdown, itemText);
          }
        }
        case "p", "div", "section", "article", "blockquote", "pre" -> {
          String text = child.text().trim();
          if (!text.isEmpty()) {
            nodes.add(
                new Node(
                    BlockType.TEXT,
                    text,
                    List.of(),
                    ids.next(),
                    currentParentId(titleStack),
                    buildPathInfo(titleStack),
                    null,
                    null,
                    null));
            appendMarkdown(markdown, text);
          }
        }
        default -> {

          collectHierarchical(child, nodes, ids, titleStack, markdown);
        }
      }
    }
  }

  public static int currentParentId(Deque<TitleFrame> titleStack) {
    return titleStack.isEmpty() ? -1 : titleStack.peek().nodeId();
  }

  public static PathInfo buildPathInfo(Deque<TitleFrame> titleStack) {
    if (titleStack.isEmpty()) {
      return emptyPathInfo();
    }
    List<PathEntry> path = new ArrayList<>();
    StringBuilder context = new StringBuilder();
    java.util.Iterator<TitleFrame> it = titleStack.descendingIterator();
    while (it.hasNext()) {
      TitleFrame frame = it.next();
      path.add(new PathEntry(frame.nodeId(), "Title", frame.title()));
      if (context.length() > 0) {
        context.append(PATH_DELIMITER);
      }
      context.append(frame.title());
    }
    return new PathInfo(context.toString(), path);
  }

  public static PathInfo emptyPathInfo() {
    return new PathInfo("", List.of());
  }

  public static void appendMarkdown(StringBuilder markdown, String text) {
    if (text.isEmpty()) {
      return;
    }
    if (markdown.length() > 0) {
      markdown.append("\n\n");
    }
    markdown.append(text);
  }

  private record TitleFrame(int level, int nodeId, String title) {}
}
