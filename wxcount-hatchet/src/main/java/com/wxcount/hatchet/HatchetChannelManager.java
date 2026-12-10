/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class HatchetChannelManager {

  static final Metadata.Key<String> AUTHORIZATION_METADATA_KEY =
      Metadata.Key.of("Authorization", Metadata.ASCII_STRING_MARSHALLER);

  static final String BEARER_PREFIX = "Bearer ";

  static final int KEEPALIVE_TIME_SECONDS = 30;

  static final int KEEPALIVE_TIMEOUT_SECONDS = 10;

  private final HatchetProperties properties;
  private final List<ClientInterceptor> bearerTokenInterceptors;
  private ManagedChannel channel;

  public HatchetChannelManager(HatchetProperties properties) {
    this.properties = properties;
    this.bearerTokenInterceptors =
        properties.getToken() == null || properties.getToken().isBlank()
            ? Collections.emptyList()
            : List.of(new BearerTokenClientInterceptor(properties.getToken()));
  }

  @PostConstruct
  public void init() {
    this.channel =
        buildManagedChannel(
            properties.getHost(),
            properties.getPort(),
            properties.getToken(),
            properties.getTls().isEnabled());
    log.info(
        "Hatchet channel initialized: {}:{} tls={}",
        properties.getHost(),
        properties.getPort(),
        properties.getTls().isEnabled());
  }

  public ManagedChannel getChannel() {
    if (channel == null) {
      init();
    }
    return channel;
  }

  public String getToken() {
    return properties.getToken();
  }

  public boolean isTlsEnabled() {
    return properties.getTls().isEnabled();
  }

  public String getAuthority() {
    return properties.getHost() + ":" + properties.getPort();
  }

  public List<ClientInterceptor> getBearerTokenInterceptors() {
    return bearerTokenInterceptors;
  }

  @PreDestroy
  public void close() {
    if (channel != null && !channel.isShutdown()) {
      channel.shutdown();
    }
  }

  static ManagedChannel buildManagedChannel(
      String host, int port, String token, boolean tlsEnabled) {
    ManagedChannelBuilder<?> builder = ManagedChannelBuilder.forAddress(host, port);

    if (tlsEnabled) {
      builder = builder.useTransportSecurity();
    } else {
      builder = builder.usePlaintext();
    }

    if (token != null && !token.isBlank()) {
      builder = builder.intercept(new BearerTokenClientInterceptor(token));
    }

    builder =
        builder
            .keepAliveTime(KEEPALIVE_TIME_SECONDS, TimeUnit.SECONDS)
            .keepAliveTimeout(KEEPALIVE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .keepAliveWithoutCalls(true);

    return builder.build();
  }

  static final class BearerTokenClientInterceptor implements ClientInterceptor {

    private final String token;

    BearerTokenClientInterceptor(String token) {
      this.token = token;
    }

    @Override
    @SuppressWarnings("PMD.TypeParameterNamingConventions")
    public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
        MethodDescriptor<ReqT, RespT> method, CallOptions callOptions, Channel next) {
      ClientCall<ReqT, RespT> call = next.newCall(method, callOptions);
      return new ForwardingClientCall.SimpleForwardingClientCall<>(call) {
        @Override
        public void start(ClientCall.Listener<RespT> responseListener, Metadata headers) {
          headers.put(AUTHORIZATION_METADATA_KEY, BEARER_PREFIX + token);
          super.start(responseListener, headers);
        }
      };
    }

    @Override
    public String toString() {
      return "BearerTokenClientInterceptor{token=<redacted>}";
    }
  }
}
