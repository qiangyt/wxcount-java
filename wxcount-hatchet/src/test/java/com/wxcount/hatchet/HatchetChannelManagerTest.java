/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HatchetChannelManagerTest {

  private HatchetChannelManager manager;

  @AfterEach
  void cleanup() {
    if (manager != null) {
      manager.close();
    }
  }

  @Test
  void channel_shouldBeCreated() {
    manager = newManager("localhost", 7077, "tok-1", false);
    ManagedChannel channel = manager.getChannel();
    assertThat(channel).isNotNull();
    assertThat(channel.isShutdown()).isFalse();
  }

  @Test
  void channel_whenTokenNonNull_shouldHaveBearerTokenInterceptor() {
    manager = newManager("localhost", 7077, "Bearer abc123", false);
    var interceptors = manager.getBearerTokenInterceptors();
    assertThat(interceptors).hasSize(1);
    assertThat(manager.getToken()).isEqualTo("Bearer abc123");
  }

  @Test
  void channel_whenTokenNull_shouldNotAttachBearerTokenInterceptor() {
    manager = newManager("localhost", 7077, null, false);
    assertThat(manager.getBearerTokenInterceptors()).isEmpty();
  }

  @Test
  void channel_whenTlsDisabled_shouldUsePlaintext() {
    manager = newManager("localhost", 7077, null, false);
    assertThat(manager.isTlsEnabled()).isFalse();
    assertThat(manager.getAuthority()).isEqualTo("localhost:7077");
  }

  @Test
  void channel_whenTlsEnabled_shouldUseTransportSecurity() {
    manager = newManager("localhost", 7077, null, true);
    assertThat(manager.isTlsEnabled()).isTrue();
  }

  @Test
  void close_shouldShutdownChannel() {
    manager = newManager("localhost", 7077, null, false);
    ManagedChannel channel = manager.getChannel();
    assertThat(channel.isShutdown()).isFalse();
    manager.close();
    assertThat(channel.isShutdown()).isTrue();
  }

  private static HatchetChannelManager newManager(
      String host, int port, String token, boolean tlsEnabled) {
    var props = new HatchetProperties();
    props.setHost(host);
    props.setPort(port);
    props.setToken(token);
    props.setTls(new HatchetProperties.Tls());
    props.getTls().setEnabled(tlsEnabled);
    return new HatchetChannelManager(props);
  }

  @Test
  @SuppressWarnings("unchecked")
  void bearerInterceptor_start_shouldInjectBearerAuthorizationHeader() {
    manager = newManager("localhost", 7077, "tok-1", false);
    ClientInterceptor interceptor = manager.getBearerTokenInterceptors().get(0);

    Channel next = mock(Channel.class);
    ClientCall<Object, Object> innerCall = mock(ClientCall.class);
    when(next.newCall(any(MethodDescriptor.class), any(CallOptions.class))).thenReturn(innerCall);

    ClientCall<Object, Object> call =
        interceptor.interceptCall(
            mock(MethodDescriptor.class),
            CallOptions.DEFAULT.withAuthority("localhost:7077"),
            next);

    Metadata headers = new Metadata();
    ClientCall.Listener<Object> listener = mock(ClientCall.Listener.class);
    call.start(listener, headers);

    assertThat(headers.get(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER)))
        .isEqualTo("Bearer tok-1");
    verify(innerCall).start(same(listener), same(headers));
  }

  @Test
  void bearerInterceptor_toString_shouldRedactToken() {
    manager = newManager("localhost", 7077, "secret-token-value", false);

    String text = manager.getBearerTokenInterceptors().get(0).toString();

    assertThat(text).contains("<redacted>").doesNotContain("secret-token-value");
  }
}
