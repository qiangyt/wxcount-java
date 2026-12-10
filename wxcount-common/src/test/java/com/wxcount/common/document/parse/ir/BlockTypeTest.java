package com.wxcount.common.document.parse.ir;

import com.wxcount.common.exception.BadRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("BlockType 块类型枚举")
class BlockTypeTest {

  @Test
  @DisplayName("values 恰好 7 个：4 实测值 + 3 预留值")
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

  @ParameterizedTest(name = "fromString(\"{0}\") 对齐 EasyDoc type")
  @ValueSource(strings = {"Title", "Text", "Table", "Figure"})
  @DisplayName("fromString 对齐 EasyDoc type 字符串（首字母大写）")
  void fromString_easydocType(String easydocType) {
    BlockType expected = BlockType.valueOf(easydocType.toUpperCase());
    assertEquals(expected, BlockType.fromString(easydocType));
  }

  @ParameterizedTest(name = "fromString(\"{0}\") 大小写不敏感")
  @ValueSource(strings = {"title", "TITLE", "text", "TEXT", "table", "TABLE", "figure", "FIGURE"})
  @DisplayName("fromString 大小写不敏感")
  void fromString_caseInsensitive(String input) {
    assertEquals(BlockType.valueOf(input.toUpperCase()), BlockType.fromString(input));
  }

  @ParameterizedTest(name = "fromString(\"{0}\") 预留值也可解析")
  @ValueSource(strings = {"Formula", "Footnote", "ListItem", "list_item", "LIST_ITEM"})
  @DisplayName("fromString 预留值解析")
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

  @ParameterizedTest(name = "fromString(\"{0}\") 非法值 fail-fast")
  @ValueSource(strings = {"Header", "Footer", "Paragraph", "", "  ", "TITLES"})
  @DisplayName("fromString 非法值抛 BadRequestException")
  void fromString_illegalThrows(String input) {
    assertThrows(BadRequestException.class, () -> BlockType.fromString(input));
  }

  @Test
  @DisplayName("fromString(null) fail-fast")
  void fromString_nullThrows() {
    assertThrows(BadRequestException.class, () -> BlockType.fromString(null));
  }
}
