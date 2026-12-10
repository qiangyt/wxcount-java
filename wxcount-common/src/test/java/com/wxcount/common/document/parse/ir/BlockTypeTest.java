/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse.ir;

import com.wxcount.common.exception.BadRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("BlockType block type enum")
class BlockTypeTest {

  @ParameterizedTest(name = "toUpperSnake(\"{0}\") → \"{1}\"")
  @org.junit.jupiter.params.provider.CsvSource({
    "Title,TITLE",
    "Text,TEXT",
    "ListItem,LIST_ITEM",
    "Formula,FORMULA",
    "LIST_ITEM,LIST_ITEM",
    "TITLE,TITLE",
    "title,TITLE",
    "PascalCase,PASCAL_CASE",
    "ListItemX,LIST_ITEM_X",
    "A,A",
  })
  @DisplayName(
      "toUpperSnake: PascalCase/camelCase -> UPPER_SNAKE (insert underscore at lowercase->uppercase camel boundary)")
  void toUpperSnake_variants(String input, String expected) {
    assertEquals(expected, BlockType.toUpperSnake(input));
  }

  @Test
  @DisplayName(
      "toUpperSnake: 'HTTPError' -> 'HTTPERROR' (algorithm only inserts underscore at lowercase->uppercase boundary, consecutive capitals not split)")
  void toUpperSnake_consecutiveCapitalsNotSplit() {

    assertEquals("HTTPERROR", BlockType.toUpperSnake("HTTPError"));

    assertEquals("A_B_C", BlockType.toUpperSnake("A_B_C"));

    assertEquals("TITLE", BlockType.toUpperSnake("TITLE"));

    assertEquals("A", BlockType.toUpperSnake("A"));
  }

  @Test
  @DisplayName("toUpperSnake: empty string -> empty string")
  void toUpperSnake_empty() {
    assertEquals("", BlockType.toUpperSnake(""));
  }

  @Test
  @DisplayName("values exactly 7: 4 measured values + 3 reserved values")
  void values_exactlySeven() {
    assertEquals(7, BlockType.values().length);

    assertEquals(BlockType.TITLE, BlockType.valueOf("TITLE"));
    assertEquals(BlockType.TEXT, BlockType.valueOf("TEXT"));
    assertEquals(BlockType.TABLE, BlockType.valueOf("TABLE"));
    assertEquals(BlockType.FIGURE, BlockType.valueOf("FIGURE"));

    assertEquals(BlockType.FORMULA, BlockType.valueOf("FORMULA"));
    assertEquals(BlockType.FOOTNOTE, BlockType.valueOf("FOOTNOTE"));
    assertEquals(BlockType.LIST_ITEM, BlockType.valueOf("LIST_ITEM"));
  }

  @ParameterizedTest(name = "fromString(\"{0}\") aligns with EasyDoc type")
  @ValueSource(strings = {"Title", "Text", "Table", "Figure"})
  @DisplayName("fromString aligns with EasyDoc type string (capitalized)")
  void fromString_easydocType(String easydocType) {
    BlockType expected = BlockType.valueOf(easydocType.toUpperCase());
    assertEquals(expected, BlockType.fromString(easydocType));
  }

  @ParameterizedTest(name = "fromString(\"{0}\") case-insensitive")
  @ValueSource(strings = {"title", "TITLE", "text", "TEXT", "table", "TABLE", "figure", "FIGURE"})
  @DisplayName("fromString case-insensitive")
  void fromString_caseInsensitive(String input) {
    assertEquals(BlockType.valueOf(input.toUpperCase()), BlockType.fromString(input));
  }

  @ParameterizedTest(name = "fromString(\"{0}\") reserved values also parse")
  @ValueSource(strings = {"Formula", "Footnote", "ListItem", "list_item", "LIST_ITEM"})
  @DisplayName("fromString reserved value parsing")
  void fromString_reserved(String input) {
    BlockType result = BlockType.fromString(input);
    BlockType expected =
        switch (input) {
          case "Formula" -> BlockType.FORMULA;
          case "Footnote" -> BlockType.FOOTNOTE;
          default -> BlockType.LIST_ITEM;
        };
    assertEquals(expected, result);
  }

  @ParameterizedTest(name = "fromString(\"{0}\") illegal value fail-fast")
  @ValueSource(strings = {"Header", "Footer", "Paragraph", "", "  ", "TITLES"})
  @DisplayName("fromString illegal value throws BadRequestException")
  void fromString_illegalThrows(String input) {
    assertThrows(BadRequestException.class, () -> BlockType.fromString(input));
  }

  @Test
  @DisplayName("fromString(null) fail-fast")
  void fromString_nullThrows() {
    assertThrows(BadRequestException.class, () -> BlockType.fromString(null));
  }
}
