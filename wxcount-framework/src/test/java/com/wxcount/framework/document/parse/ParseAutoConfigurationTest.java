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

@DisplayName("ParseAutoConfiguration（§4 parser bean 装配）")
class ParseAutoConfigurationTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ParseAutoConfiguration.class));

  @Test
  @DisplayName("默认装配：全部 §4 parser bean 存在 + textChunker 已删（§8）+ PdfTextExtractor 已删（§7）")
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
      "两 HtmlParser bean 名区分（htmlFlatParser/htmlHierarchicalParser），mode 一 FLAT 一 HIERARCHICAL")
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
  @DisplayName("EasyDocProperties 默认值：baseUrl=云端、mode=pro、timeout=300")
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
  @DisplayName("agent.cloud.easydoc.* 属性绑定生效（relaxed binding）")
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
      "ParserFactory 路由端到端：pdf FLAT→PdfBoxParser、pdf HIERARCHICAL→EasyDocParser、html 两 mode 区分")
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
  @DisplayName("下游覆盖：自定义 Parser bean 时 @ConditionalOnMissingBean 生效")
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
  @DisplayName("Parser bean 列表注入：ParserFactoryImpl 收到全部 6 个 Parser")
  void shouldInjectAllParsersIntoFactory() {
    runner.run(
        ctx -> {

          assertThat(ctx.getBeanProvider(Parser.class).stream().count()).isEqualTo(6);
        });
  }
}
