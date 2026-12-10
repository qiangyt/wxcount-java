/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse.txt;

import com.wxcount.common.document.parse.NodeIdCounter;
import com.wxcount.common.document.parse.Parser;
import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.Node;
import com.wxcount.common.document.parse.ir.ParseIR;
import com.wxcount.common.document.parse.ir.PathInfo;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class TxtParser implements Parser {

  private static final Pattern PARAGRAPH_SPLIT = Pattern.compile("\\s*\\n\\s*\\n+\\s*");

  @Override
  public ParseIR parse(InputStream in, String format) throws IOException {
    String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    List<Node> nodes = new ArrayList<>();
    NodeIdCounter ids = new NodeIdCounter();
    for (String raw : PARAGRAPH_SPLIT.split(text)) {
      String paragraph = raw.trim();
      if (paragraph.isEmpty()) {
        continue;
      }
      nodes.add(
          new Node(
              BlockType.TEXT,
              paragraph,
              List.of(),
              ids.next(),
              -1,
              emptyPathInfo(),
              null,
              null,
              null));
    }
    return new ParseIR(null, nodes, text);
  }

  public static PathInfo emptyPathInfo() {
    return new PathInfo("", List.of());
  }
}
