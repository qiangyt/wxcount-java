/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.json.JacksonHelper;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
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
    JsonRpcServer server = newServer(250);
    WebSocketSession session = openSession(server, "agent-1");

    long until = System.currentTimeMillis() + 600;
    while (System.currentTimeMillis() < until) {
      server.handler().handleMessage(session, new TextMessage(PING));
      Thread.sleep(100);
    }
    verify(session, never()).close(any());

    verify(session, timeout(2_000)).close(CloseStatus.GOING_AWAY);
  }

  @Test
  void supersededConnectionPingIgnoredAndWatchdogCancelled() throws Exception {
    JsonRpcServer server = newServer(200);
    WebSocketSession oldSession = openSession(server, "agent-1");
    WebSocketSession newSession = openSession(server, "agent-1");

    server.handler().handleMessage(oldSession, new TextMessage(PING));
    verify(oldSession, never()).sendMessage(any());

    verify(newSession, timeout(2_000)).close(CloseStatus.GOING_AWAY);
    verify(oldSession, never()).close(any());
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
  void nonPositiveSilenceWindowIsRejected() {
    assertThatThrownBy(() -> new JsonRpcServer(JacksonHelper.DEFAULT, Duration.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new JsonRpcServer(JacksonHelper.DEFAULT, Duration.ofMillis(-1)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new JsonRpcServer(JacksonHelper.DEFAULT, null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
