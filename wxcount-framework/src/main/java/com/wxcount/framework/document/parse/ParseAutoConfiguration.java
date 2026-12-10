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
import com.wxcount.common.json.Jackson;
import com.wxcount.framework.misc.JacksonConfiguration;
import java.util.List;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

@AutoConfiguration
@ConditionalOnClass(ParserFactory.class)
@EnableConfigurationProperties(ParseProperties.class)

@Import(JacksonConfiguration.class)
public class ParseAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  public PdfBoxParser pdfBoxParser() {
    return new PdfBoxParser();
  }

  @Bean
  @ConditionalOnMissingBean
  public MarkdownParser markdownParser() {
    return new MarkdownParser();
  }

  @Bean
  @ConditionalOnMissingBean
  public TxtParser txtParser() {
    return new TxtParser();
  }

  @Bean
  @ConditionalOnMissingBean(name = "htmlFlatParser")
  public HtmlParser htmlFlatParser() {
    return new HtmlParser(ParseMode.FLAT);
  }

  @Bean
  @ConditionalOnMissingBean(name = "htmlHierarchicalParser")
  public HtmlParser htmlHierarchicalParser() {
    return new HtmlParser(ParseMode.HIERARCHICAL);
  }

  @Bean
  @ConditionalOnMissingBean
  @ConfigurationProperties("agent.cloud.easydoc")
  public EasyDocProperties easyDocProperties() {
    return new EasyDocProperties();
  }

  @Bean(destroyMethod = "close")
  @ConditionalOnMissingBean(name = "easyDocHttpClient")
  public CloseableHttpClient easyDocHttpClient() {
    RequestConfig requestConfig =
        RequestConfig.custom()
            .setConnectTimeout(Timeout.ofSeconds(10))
            .setConnectionRequestTimeout(Timeout.ofSeconds(10))
            .setResponseTimeout(Timeout.ofSeconds(30))
            .build();
    return HttpClients.custom()
        .setDefaultRequestConfig(requestConfig)
        .evictIdleConnections(TimeValue.ofSeconds(30))
        .build();
  }

  @Bean
  @ConditionalOnMissingBean
  public EasyDocClient easyDocClient(
      @Qualifier("easyDocHttpClient") CloseableHttpClient httpClient,
      EasyDocProperties properties) {
    return new EasyDocClient(httpClient, properties);
  }

  @Bean
  @ConditionalOnMissingBean
  public EasyDocParser easyDocParser(
      EasyDocClient client, Jackson jackson, EasyDocProperties properties) {
    return new EasyDocParser(client, jackson, properties);
  }

  @Bean
  @ConditionalOnMissingBean
  public ParserFactory parserFactory(List<Parser> parsers) {
    return new ParserFactoryImpl(parsers);
  }
}
