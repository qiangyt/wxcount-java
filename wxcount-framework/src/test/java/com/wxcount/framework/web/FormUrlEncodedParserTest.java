/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.exception.BusinessException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FormUrlEncodedParserTest {

  @Test
  void skipsEmptySegmentsAndPreservesPlusDuplicatesAndNul() throws Exception {
    Map<String, List<String>> values = new LinkedHashMap<>();

    FormUrlEncodedParser.parse(
        new StringReader("&&a=1&plus=a+b&nul=%00&dup=1&dup=2&&"),
        StandardCharsets.UTF_8,
        values,
        new ParameterBudget(1000),
        1024);

    assertThat(values).containsOnlyKeys("a", "plus", "nul", "dup");
    assertThat(values.get("plus")).containsExactly("a b");
    assertThat(values.get("nul")).containsExactly("\u0000");
    assertThat(values.get("dup")).containsExactly("1", "2");
  }

  @Test
  void rejectsEmptyParameterName() {
    assertThatThrownBy(
            () ->
                FormUrlEncodedParser.parse(
                    new StringReader("=value"),
                    StandardCharsets.UTF_8,
                    new LinkedHashMap<>(),
                    new ParameterBudget(10),
                    1024))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void rejectsMalformedPercentEncoding() {
    for (String input : new String[] {"%ZZ=value", "%=value", "%A=value"}) {
      assertThatThrownBy(
              () ->
                  FormUrlEncodedParser.parse(
                      new StringReader(input),
                      StandardCharsets.UTF_8,
                      new LinkedHashMap<>(),
                      new ParameterBudget(10),
                      1024))
          .isInstanceOf(BusinessException.class);
    }
  }

  @Test
  void rejectsMalformedUtf8() {
    assertThatThrownBy(
            () ->
                FormUrlEncodedParser.parse(
                    new StringReader("%C3%28=value"),
                    StandardCharsets.UTF_8,
                    new LinkedHashMap<>(),
                    new ParameterBudget(10),
                    1024))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void enforcesSharedParameterBudget() {
    ParameterBudget budget = new ParameterBudget(1);
    Map<String, List<String>> values = new LinkedHashMap<>();

    assertThatThrownBy(
            () ->
                FormUrlEncodedParser.parse(
                    new StringReader("a=1&b=2"), StandardCharsets.UTF_8, values, budget, 1024))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void rejectsSingleFieldAboveConfiguredByteLimit() {
    assertThatThrownBy(
            () ->
                FormUrlEncodedParser.parse(
                    new StringReader("name=abcdef"),
                    StandardCharsets.UTF_8,
                    new LinkedHashMap<>(),
                    new ParameterBudget(10),
                    5))
        .isInstanceOf(RequestParameterException.class)
        .hasMessageContaining("5");
  }
}
