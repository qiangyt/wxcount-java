/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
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
  private final HttpMessageSerializer serializer;
  private final RemoteErrorMapper errorMapper;
  private final HttpExchange httpExchange;

  private ApiClient(
      CloseableHttpClient client,
      HeaderProvider headerProvider,
      HttpMessageSerializer serializer,
      RemoteErrorMapper errorMapper,
      HttpExchange httpExchange) {
    this.client = client;
    this.headerProvider = headerProvider;
    this.serializer = serializer;
    this.errorMapper = errorMapper;
    this.httpExchange = httpExchange;
  }

  protected ApiClient(ApiClient other) {
    this.client = other.client;
    this.headerProvider = other.headerProvider;
    this.serializer = other.serializer;
    this.errorMapper = other.errorMapper;
    this.httpExchange = other.httpExchange;
  }

  public HttpExchange exchange() {
    return httpExchange;
  }

  public static Builder builder() {
    return new Builder();
  }

  public static class Builder {
    private String baseUrl;
    private Timeout timeout = DEFAULT_TIMEOUT;
    private String authUser;
    private String authPassword;
    private String bearerToken;

    @SuppressWarnings("PMD.UseConcurrentHashMap")
    private final Map<String, String> defaultHeaders = new HashMap<>();

    private HttpMessageSerializer serializer = new JacksonHttpMessageSerializer();
    private RemoteErrorMapper errorMapper;

    public Builder baseUrl(String baseUrl) {
      this.baseUrl = baseUrl;
      return this;
    }

    public Builder timeout(Timeout timeout) {
      this.timeout = timeout;
      return this;
    }

    public Builder basicAuth(String username, String password) {
      this.authUser = username;
      this.authPassword = password;
      return this;
    }

    public Builder bearerToken(String token) {
      this.bearerToken = token;
      return this;
    }

    public Builder defaultHeader(String name, String value) {
      this.defaultHeaders.put(name, value);
      return this;
    }

    public Builder serializer(HttpMessageSerializer serializer) {
      this.serializer = serializer;
      return this;
    }

    public Builder errorMapper(RemoteErrorMapper errorMapper) {
      this.errorMapper = errorMapper;
      return this;
    }

    public ApiClient build() {

      MapHeaderProvider headerProvider = new MapHeaderProvider(defaultHeaders);
      if (authUser != null && authPassword != null) {
        String credentials = authUser + ":" + authPassword;
        String encoded =
            Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        headerProvider.withHeader("Authorization", "Basic " + encoded);
      }
      if (bearerToken != null) {
        headerProvider.withBearerToken(bearerToken);
      }

      RemoteErrorMapper mapper =
          errorMapper != null ? errorMapper : new DefaultRemoteErrorMapper(serializer);

      RequestConfig reqConfig =
          RequestConfig.custom()
              .setConnectionRequestTimeout(timeout)
              .setResponseTimeout(timeout)
              .build();
      CloseableHttpClient httpClient =
          HttpClients.custom().setDefaultRequestConfig(reqConfig).build();

      HttpExchange httpExchange = new HttpExchange(httpClient, serializer, headerProvider, mapper);
      if (baseUrl != null) {
        httpExchange.setBaseUrl(baseUrl);
      }

      return new ApiClient(httpClient, headerProvider, serializer, mapper, httpExchange);
    }
  }

  @Override
  public void close() throws IOException {
    client.close();
  }
}
