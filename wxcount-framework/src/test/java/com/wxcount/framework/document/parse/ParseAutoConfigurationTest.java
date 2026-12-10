/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.parse;

import com.wxcount.common.document.easydoc.EasyDocClient;
import com.wxcount.common.document.easydoc.EasyDocParser;
import com.wxcount.common.document.easydoc.EasyDocProperties;
import com.wxcount.common.document.parse.ParseMode;
import com.wxcount.common.document.parse.Parser;
import com.wxcount.common.document.parse.ParserFactory;
import com.wxcount.common.document.parse.ParserFactoryImpl;
import com.wxcount.common.document.parse.html.HtmlParser;
import com.wxcount.common.document.parse.markdown.MarkdownParser;
import com.wxcount.common.document.parse.pdf.PdfBoxParser;
import com.wxcount.common.document.parse.txt.TxtParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ParseAutoConfiguration (§4 parser bean assembly)")
class ParseAutoConfigurationTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ParseAutoConfiguration.class));

  @Test
  @DisplayName(
      "default assembly: all §4 parser beans present + textChunker removed (§8) + PdfTextExtractor removed (§7)")
  void shouldRegisterAllParserBeans() {
    runner.run(
        ctx -> {

          assertThat(ctx).hasSingleBean(PdfBoxParser.class);
          assertThat(ctx).hasSingleBean(MarkdownParser.class);
          assertThat(ctx).hasSingleBean(TxtParser.class);

          assertThat(ctx).hasSingleBean(EasyDocProperties.class);
          assertThat(ctx).hasSingleBean(EasyDocClient.class);
          assertThat(ctx).hasSingleBean(EasyDocParser.class);

          assertThat(ctx).hasSingleBean(ParserFactory.class);
          assertThat(ctx.getBean(ParserFactory.class)).isInstanceOf(ParserFactoryImpl.class);

          assertThat(ctx).doesNotHaveBean("textChunker");

          assertThat(ctx).doesNotHaveBean("pdfTextExtractor");
        });
  }

  @Test
  @DisplayName(
      "two HtmlParser beans with distinct names (htmlFlatParser/htmlHierarchicalParser), one FLAT and one HIERARCHICAL mode")
  void shouldRegisterTwoHtmlParserBeansWithDistinctModes() {
    runner.run(
        ctx -> {
          assertThat(ctx).hasBean("htmlFlatParser");
          assertThat(ctx).hasBean("htmlHierarchicalParser");
          HtmlParser flat = ctx.getBean("htmlFlatParser", HtmlParser.class);
          HtmlParser hierarchical = ctx.getBean("htmlHierarchicalParser", HtmlParser.class);
          assertThat(flat.mode()).isEqualTo(ParseMode.FLAT);
          assertThat(hierarchical.mode()).isEqualTo(ParseMode.HIERARCHICAL);
          assertThat(flat).isNotSameAs(hierarchical);
        });
  }

  @Test
  @DisplayName("EasyDocProperties defaults: baseUrl=cloud, mode=pro, timeout=300")
  void shouldBindEasyDocPropertiesDefaults() {
    runner.run(
        ctx -> {
          EasyDocProperties props = ctx.getBean(EasyDocProperties.class);
          assertThat(props.getBaseUrl()).isEqualTo("https://api.easylink-ai.com");
          assertThat(props.getParseMode()).isEqualTo("pro");
          assertThat(props.getTimeoutSeconds()).isEqualTo(300);
        });
  }

  @Test
  @DisplayName("agent.cloud.easydoc.* property binding works (relaxed binding)")
  void shouldBindEasyDocPropertiesFromConfig() {
    runner
        .withPropertyValues(
            "agent.cloud.easydoc.base-url=http://easydoc.internal",
            "agent.cloud.easydoc.api-key=test-key",
            "agent.cloud.easydoc.parse-mode=standard",
            "agent.cloud.easydoc.timeout-seconds=120")
        .run(
            ctx -> {
              EasyDocProperties props = ctx.getBean(EasyDocProperties.class);
              assertThat(props.getBaseUrl()).isEqualTo("http://easydoc.internal");
              assertThat(props.getApiKey()).isEqualTo("test-key");
              assertThat(props.getParseMode()).isEqualTo("standard");
              assertThat(props.getTimeoutSeconds()).isEqualTo(120);
            });
  }

  @Test
  @DisplayName(
      "ParserFactory routing end-to-end: pdf FLAT→PdfBoxParser, pdf HIERARCHICAL→EasyDocParser, html distinguished by two modes")
  void shouldWireParserFactoryRouting() {
    runner.run(
        ctx -> {
          ParserFactory factory = ctx.getBean(ParserFactory.class);
          assertThat(factory.flatParserFor("pdf")).isInstanceOf(PdfBoxParser.class);
          assertThat(factory.hierarchicalParserFor("pdf")).isInstanceOf(EasyDocParser.class);
          assertThat(factory.flatParserFor("md")).isInstanceOf(MarkdownParser.class);
          assertThat(factory.flatParserFor("txt")).isInstanceOf(TxtParser.class);

          assertThat(((HtmlParser) factory.flatParserFor("html")).mode()).isEqualTo(ParseMode.FLAT);
          assertThat(((HtmlParser) factory.hierarchicalParserFor("html")).mode())
              .isEqualTo(ParseMode.HIERARCHICAL);
        });
  }

  @Test
  @DisplayName(
      "downstream override: @ConditionalOnMissingBean applies when a custom Parser bean is defined")
  void shouldAllowDownstreamOverride() {
    runner
        .withBean(
            PdfBoxParser.class,
            () ->
                new PdfBoxParser() {
                  @Override
                  public String toString() {
                    return "custom-pdfbox";
                  }
                })
        .run(
            ctx -> {
              assertThat(ctx).hasSingleBean(PdfBoxParser.class);
              assertThat(ctx.getBean(PdfBoxParser.class).toString()).isEqualTo("custom-pdfbox");
            });
  }

  @Test
  @DisplayName("Parser bean list injection: ParserFactoryImpl receives all 6 Parsers")
  void shouldInjectAllParsersIntoFactory() {
    runner.run(
        ctx -> {

          assertThat(ctx.getBeanProvider(Parser.class).stream().count()).isEqualTo(6);
        });
  }
}
