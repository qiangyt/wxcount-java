/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.json.JacksonHelper;
import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JsonRpcServerPingTest {

  private static final String PING = "{\"jsonrpc\":\"2.0\",\"method\":\"_ping\"}";

  private JsonRpcServer newServer(long silenceMs) {
    return new JsonRpcServer(JacksonHelper.DEFAULT, Duration.ofMillis(silenceMs));
  }

  private WebSocketSession openSession(JsonRpcServer server, String key) throws Exception {
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.isOpen()).thenReturn(true);
    when(session.getId()).thenReturn("sess-" + key);
    Map<String, Object> attributes = new HashMap<>();
    attributes.put(JsonRpcServerHandler.ATTR_CONNECTION_KEY, key);
    when(session.getAttributes()).thenReturn(attributes);
    server.handler().afterConnectionEstablished(session);
    return session;
  }

  @Test
  void pingIsAnsweredWithPongWithoutBubblingToNotifyListener() throws Exception {
    JsonRpcServer server = newServer(60_000);
    AtomicReference<JsonRpcRequest> received = new AtomicReference<>();
    server.onNotify((key, request) -> received.set(request));
    WebSocketSession session = openSession(server, "agent-1");

    server.handler().handleMessage(session, new TextMessage(PING));

    ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
    verify(session, timeout(1_000)).sendMessage(sent.capture());
    assertThat(sent.getValue().getPayload())
        .contains("\"method\":\"_pong\"")
        .doesNotContain("\"id\"");
    assertThat(received.get()).as("_ping must not bubble to host listener").isNull();
  }

  @Test
  void pingSilenceClosesSession() throws Exception {
    JsonRpcServer server = newServer(200);
    WebSocketSession session = openSession(server, "agent-1");

    verify(session, timeout(2_000)).close(CloseStatus.GOING_AWAY);
  }

  @Test
  void periodicPingKeepsSessionAliveUntilSilence() throws Exception {
    JsonRpcServer server = newServer(3_000);
    WebSocketSession session = openSession(server, "agent-1");

    long pingPhaseEnd = System.currentTimeMillis() + 3_500;
    while (System.currentTimeMillis() < pingPhaseEnd) {
      server.handler().handleMessage(session, new TextMessage(PING));
      Thread.sleep(500);
    }
    verify(session, never()).close(any());

    verify(session, timeout(10_000)).close(CloseStatus.GOING_AWAY);
  }

  @Test
  void supersededConnectionPingIgnoredAndWatchdogCancelled() throws Exception {
    JsonRpcServer server = newServer(200);
    WebSocketSession oldSession = openSession(server, "agent-1");
    WebSocketSession newSession = openSession(server, "agent-1");

    server.handler().handleMessage(oldSession, new TextMessage(PING));
    verify(oldSession, never()).sendMessage(any());

    verify(newSession, timeout(2_000)).close(CloseStatus.GOING_AWAY);
    verify(oldSession, times(1)).close(any());
  }

  @Test
  void disconnectCancelsWatchdog() throws Exception {
    JsonRpcServer server = newServer(150);
    WebSocketSession session = openSession(server, "agent-1");

    server.handler().afterConnectionClosed(session, CloseStatus.NORMAL);
    Thread.sleep(500);

    verify(session, never()).close(any());
  }

  @Test
  void watchdogCloseFailureStillFinalizesDisconnect() throws Exception {
    JsonRpcServer server = newServer(150);
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.isOpen()).thenReturn(true);
    when(session.getId()).thenReturn("sess-agent-1");
    doThrow(new IOException("already broken")).when(session).close(any(CloseStatus.class));
    Map<String, Object> attributes = new HashMap<>();
    attributes.put(JsonRpcServerHandler.ATTR_CONNECTION_KEY, "agent-1");
    when(session.getAttributes()).thenReturn(attributes);
    server.handler().afterConnectionEstablished(session);
    List<CloseStatus> statuses = new CopyOnWriteArrayList<>();
    server.onDisconnect((key, status) -> statuses.add(status));

    verify(session, timeout(2_000)).close(CloseStatus.GOING_AWAY);
    awaitTrue(2_000, "disconnect finalized after close failure", () -> !statuses.isEmpty());
    assertThat(statuses).containsExactly(CloseStatus.GOING_AWAY);

    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofSeconds(1));
    assertThatThrownBy(f::join)
        .hasCauseInstanceOf(JsonRpcException.class)
        .satisfies(
            t ->
                assertThat(((JsonRpcException) t.getCause()).getErrorCode())
                    .isEqualTo(IjsonrpcErrorCode.NO_CONNECTION));
  }

  @Test
  void watchdogOnNonOpenSessionStillFinalizesDisconnect() throws Exception {
    JsonRpcServer server = newServer(150);
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.isOpen()).thenReturn(false);
    when(session.getId()).thenReturn("sess-agent-1");
    Map<String, Object> attributes = new HashMap<>();
    attributes.put(JsonRpcServerHandler.ATTR_CONNECTION_KEY, "agent-1");
    when(session.getAttributes()).thenReturn(attributes);
    server.handler().afterConnectionEstablished(session);
    List<CloseStatus> statuses = new CopyOnWriteArrayList<>();
    server.onDisconnect((key, status) -> statuses.add(status));

    awaitTrue(2_000, "disconnect finalized on non-open session", () -> !statuses.isEmpty());
    assertThat(statuses).containsExactly(CloseStatus.GOING_AWAY);
    verify(session, never()).close(any());
  }

  @Test
  void nonPositiveSilenceWindowIsRejected() {
    assertThatThrownBy(() -> new JsonRpcServer(JacksonHelper.DEFAULT, Duration.ZERO))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> new JsonRpcServer(JacksonHelper.DEFAULT, Duration.ofMillis(-1)))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> new JsonRpcServer(JacksonHelper.DEFAULT, null))
        .isInstanceOf(BadRequestException.class);
  }

  private static void awaitTrue(long timeoutMs, String what, BooleanSupplier condition) {
    long deadline = System.currentTimeMillis() + timeoutMs;
    while (!condition.getAsBoolean()) {
      if (System.currentTimeMillis() > deadline) {
        throw new AssertionError("timeout waiting: " + what);
      }
      try {
        Thread.sleep(10);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new AssertionError("interrupted waiting: " + what);
      }
    }
  }
}
