/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MarkdownHelperTest {

  @Test
  void testExtractCodeBlockSimple() {
    String markdown = "```java\nSystem.out.println(\"hello\");\n```";
    String result = MarkdownHelper.extractCodeBlock(markdown);
    assertEquals("System.out.println(\"hello\");", result);
  }

  @Test
  void testExtractCodeBlockWithLanguageTag() {
    String markdown = "```python\nprint('hello')\n```";
    String result = MarkdownHelper.extractCodeBlock(markdown);
    assertEquals("print('hello')", result);
  }

  @Test
  void testExtractCodeBlockNoCodeBlock() {
    String markdown = "This is plain text without code block.";
    String result = MarkdownHelper.extractCodeBlock(markdown);
    assertEquals(markdown, result);
  }

  @Test
  void testExtractCodeBlockMultipleCodeBlocks() {
    String markdown = "First:\n```java\ncode1\n```\nSecond:\n```python\ncode2\n```";
    String result = MarkdownHelper.extractCodeBlock(markdown);

    assertEquals("code1", result);
  }

  @Test
  void testExtractCodeBlockTrimmed() {
    String markdown = "```\n  indented code  \n```";
    String result = MarkdownHelper.extractCodeBlock(markdown);
    assertEquals("indented code", result);
  }

  @Test
  void testExtractCodeBlockEmptyCodeBlock() {
    String markdown = "```\n```";
    String result = MarkdownHelper.extractCodeBlock(markdown);
    assertEquals("", result);
  }

  @Test
  void testExtractCodeBlockMultiline() {
    String markdown =
        "```java\npublic class Main {\n    public static void main(String[] args) {\n        System.out.println(\"hello\");\n    }\n}\n```";
    String result = MarkdownHelper.extractCodeBlock(markdown);
    assertTrue(result.contains("public class Main"));
    assertTrue(result.contains("System.out.println"));
  }
}
