/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.rest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.util.Timeout;

public class ApiClient implements AutoCloseable {

  public static final Timeout DEFAULT_TIMEOUT = Timeout.ofSeconds(10);

  private final CloseableHttpClient client;
  private final HeaderProvider headerProvider;
  private final HttpExchange httpExchange;

  public ApiClient() {
    this(new JacksonHttpMessageSerializer(), new MapHeaderProvider(new HashMap<>()));
  }

  public ApiClient(Map<String, String> defaultHeaders) {
    this(new JacksonHttpMessageSerializer(), new MapHeaderProvider(defaultHeaders));
  }

  public ApiClient(HttpMessageSerializer serializer, HeaderProvider headerProvider) {
    this(serializer, headerProvider, new DefaultRemoteErrorMapper(serializer));
  }

  public ApiClient(
      HttpMessageSerializer serializer,
      HeaderProvider headerProvider,
      RemoteErrorMapper errorMapper) {
    this.headerProvider = headerProvider;
    RequestConfig reqConfig =
        RequestConfig.custom()
            .setConnectionRequestTimeout(DEFAULT_TIMEOUT)
            .setResponseTimeout(DEFAULT_TIMEOUT)
            .build();
    this.client = HttpClients.custom().setDefaultRequestConfig(reqConfig).build();
    this.httpExchange = new HttpExchange(client, serializer, headerProvider, errorMapper);
  }

  public ApiClient(Map<String, String> defaultHeaders, RemoteErrorMapper errorMapper) {
    this(new JacksonHttpMessageSerializer(), new MapHeaderProvider(defaultHeaders), errorMapper);
  }

  public HttpExchange exchange() {
    return httpExchange;
  }

  public ApiClient withBearerToken(String token) {
    headerProvider.withBearerToken(token);
    return this;
  }

  public ApiClient withBasicAuth(String username, String password) {
    String credentials = username + ":" + password;
    String encoded =
        Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    headerProvider.withHeader("Authorization", "Basic " + encoded);
    return this;
  }

  public ApiClient withDefaultHeader(String name, String value) {
    headerProvider.withHeader(name, value);
    return this;
  }

  public ApiClient withBaseUrl(String baseUrl) {
    httpExchange.setBaseUrl(baseUrl);
    return this;
  }

  @Override
  public void close() throws IOException {
    client.close();
  }
}
