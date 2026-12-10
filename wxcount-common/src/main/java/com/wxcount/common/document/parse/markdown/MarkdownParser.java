/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse.markdown;

import com.wxcount.common.document.parse.NodeIdCounter;
import com.wxcount.common.document.parse.Parser;
import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import com.wxcount.common.document.parse.ir.PathEntry;
import com.wxcount.common.document.parse.ir.PathInfo;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MarkdownParser implements Parser {

  private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.*)$");

  private static final Pattern LIST_ITEM = Pattern.compile("^\\s*(?:[-*]|\\d+\\.)\\s+(.*)$");

  private static final Pattern CODE_FENCE = Pattern.compile("^\\s*```");

  private static final Pattern TABLE_ROW = Pattern.compile("^\\s*\\|.*");

  private static final String PATH_DELIMITER = "//";

  @Override
  public ParseIR parse(InputStream in, String format) throws IOException {
    String markdown = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    List<Node> nodes = new ArrayList<>();

    Deque<MarkdownTitleFrame> titleStack = new ArrayDeque<>();
    NodeIdCounter ids = new NodeIdCounter();

    String[] lines = markdown.split("\n", -1);
    boolean inCodeFence = false;
    int i = 0;
    while (i < lines.length) {
      String line = lines[i];

      if (CODE_FENCE.matcher(line).find()) {
        inCodeFence = !inCodeFence;
        i++;
        continue;
      }
      if (inCodeFence) {

        i++;
        continue;
      }
      if (line.isBlank()) {
        i++;
        continue;
      }

      Matcher headingMatcher = HEADING.matcher(line);
      if (headingMatcher.matches()) {
        int level = headingMatcher.group(1).length();
        String title = headingMatcher.group(2).trim();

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
        titleStack.push(new MarkdownTitleFrame(level, titleNode.id(), title));
        i++;
        continue;
      }

      if (TABLE_ROW.matcher(line).matches()) {

        StringBuilder tableText = new StringBuilder();
        while (i < lines.length && TABLE_ROW.matcher(lines[i]).matches()) {
          if (tableText.length() > 0) {
            tableText.append('\n');
          }
          tableText.append(lines[i]);
          i++;
        }
        nodes.add(
            new Node(
                BlockType.TABLE,
                tableText.toString(),
                List.of(),
                ids.next(),
                currentParentId(titleStack),
                buildPathInfo(titleStack),
                null,
                null,
                null));
        continue;
      }

      Matcher listMatcher = LIST_ITEM.matcher(line);
      if (listMatcher.matches()) {
        nodes.add(
            new Node(
                BlockType.LIST_ITEM,
                listMatcher.group(1).trim(),
                List.of(),
                ids.next(),
                currentParentId(titleStack),
                buildPathInfo(titleStack),
                null,
                null,
                null));
        i++;
        continue;
      }

      StringBuilder paraText = new StringBuilder();
      while (i < lines.length
          && !lines[i].isBlank()
          && !CODE_FENCE.matcher(lines[i]).find()
          && !HEADING.matcher(lines[i]).matches()
          && !TABLE_ROW.matcher(lines[i]).matches()
          && !LIST_ITEM.matcher(lines[i]).matches()) {
        if (paraText.length() > 0) {
          paraText.append('\n');
        }
        paraText.append(lines[i].trim());
        i++;
      }
      if (paraText.length() > 0) {
        nodes.add(
            new Node(
                BlockType.TEXT,
                paraText.toString(),
                List.of(),
                ids.next(),
                currentParentId(titleStack),
                buildPathInfo(titleStack),
                null,
                null,
                null));
      }
    }
    return new ParseIR(null, nodes, markdown);
  }

  public static int currentParentId(Deque<MarkdownTitleFrame> titleStack) {
    return titleStack.isEmpty() ? -1 : titleStack.peek().nodeId();
  }

  public static PathInfo buildPathInfo(Deque<MarkdownTitleFrame> titleStack) {
    if (titleStack.isEmpty()) {
      return new PathInfo("", List.of());
    }

    List<PathEntry> path = new ArrayList<>();
    StringBuilder context = new StringBuilder();
    Iterator<MarkdownTitleFrame> it = titleStack.descendingIterator();
    while (it.hasNext()) {
      MarkdownTitleFrame frame = it.next();
      path.add(new PathEntry(frame.nodeId(), "Title", frame.title()));
      if (context.length() > 0) {
        context.append(PATH_DELIMITER);
      }
      context.append(frame.title());
    }
    return new PathInfo(context.toString(), path);
  }
}
