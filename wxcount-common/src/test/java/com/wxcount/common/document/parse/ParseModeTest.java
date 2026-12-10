/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse;

import com.wxcount.common.exception.BadRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("ParseMode parse mode enum")
class ParseModeTest {

  @Test
  @DisplayName("values are exactly FLAT/HIERARCHICAL")
  void values_exactlyTwo() {
    assertEquals(2, ParseMode.values().length);
    assertEquals(ParseMode.FLAT, ParseMode.valueOf("FLAT"));
    assertEquals(ParseMode.HIERARCHICAL, ParseMode.valueOf("HIERARCHICAL"));
  }

  @Test
  @DisplayName("conventional default is FLAT")
  void default_isFlat() {
    assertEquals(ParseMode.FLAT, ParseMode.DEFAULT);
  }

  @ParameterizedTest(name = "fromString(\"{0}\") parses case-insensitively")
  @ValueSource(strings = {"FLAT", "flat", "Flat", "HIERARCHICAL", "hierarchical", "Hierarchical"})
  @DisplayName("fromString is case-insensitive")
  void fromString_caseInsensitive(String input) {
    ParseMode expected = input.equalsIgnoreCase("flat") ? ParseMode.FLAT : ParseMode.HIERARCHICAL;
    assertEquals(expected, ParseMode.fromString(input));
  }

  @ParameterizedTest(name = "fromString(\"{0}\") illegal value fail-fast")
  @ValueSource(strings = {"tree", "nested", "", "  ", "FLATS"})
  @DisplayName("fromString illegal value throws BadRequestException")
  void fromString_illegalThrows(String input) {
    assertThrows(BadRequestException.class, () -> ParseMode.fromString(input));
  }

  @Test
  @DisplayName("fromString(null) fail-fast")
  void fromString_nullThrows() {
    assertThrows(BadRequestException.class, () -> ParseMode.fromString(null));
  }
}
