package com.wxcount.common.document.parse;

import com.wxcount.common.exception.BadRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("ParseMode 解析模式枚举")
class ParseModeTest {

  @Test
  @DisplayName("values 恰好为 FLAT/HIERARCHICAL 两值")
  void values_exactlyTwo() {
    assertEquals(2, ParseMode.values().length);
    assertEquals(ParseMode.FLAT, ParseMode.valueOf("FLAT"));
    assertEquals(ParseMode.HIERARCHICAL, ParseMode.valueOf("HIERARCHICAL"));
  }

  @Test
  @DisplayName("约定默认值为 FLAT")
  void default_isFlat() {
    assertEquals(ParseMode.FLAT, ParseMode.DEFAULT);
  }

  @ParameterizedTest(name = "fromString(\"{0}\") 大小写不敏感解析成功")
  @ValueSource(strings = {"FLAT", "flat", "Flat", "HIERARCHICAL", "hierarchical", "Hierarchical"})
  @DisplayName("fromString 大小写不敏感")
  void fromString_caseInsensitive(String input) {
    ParseMode expected = input.equalsIgnoreCase("flat") ? ParseMode.FLAT : ParseMode.HIERARCHICAL;
    assertEquals(expected, ParseMode.fromString(input));
  }

  @ParameterizedTest(name = "fromString(\"{0}\") 非法值 fail-fast")
  @ValueSource(strings = {"tree", "nested", "", "  ", "FLATS"})
  @DisplayName("fromString 非法值抛 BadRequestException")
  void fromString_illegalThrows(String input) {
    assertThrows(BadRequestException.class, () -> ParseMode.fromString(input));
  }

  @Test
  @DisplayName("fromString(null) fail-fast")
  void fromString_nullThrows() {
    assertThrows(BadRequestException.class, () -> ParseMode.fromString(null));
  }
}
