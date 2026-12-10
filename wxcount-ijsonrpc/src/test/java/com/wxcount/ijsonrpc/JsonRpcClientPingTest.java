/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.json.JacksonHelper;
import java.net.URI;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JsonRpcClientPingTest {

  private static final URI URI_ENDPOINT = URI.create("ws://localhost:9090/rpc");
  private static final String AUTH = "Bearer test-token";

  private JsonRpcClient newClient(
      ScriptedWebSocketClient wsClient, ReconnectPolicy policy, PingPolicy pingPolicy) {
    return new JsonRpcClient(
        JacksonHelper.DEFAULT,
        new JsonRpcDispatcher(),
        Runnable::run,
        policy,
        pingPolicy,
        wsClient,
        10_000);
  }

  private WebSocketSession openSession(ScriptedWebSocketClient wsClient) {
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.isOpen()).thenReturn(true);
    when(session.getId()).thenReturn("sess-1");
    wsClient.enqueue(CompletableFuture.completedFuture(session));
    return session;
  }

  @Test
  void pingLoopSendsPingNotificationsWithoutId() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient);
    JsonRpcClient client =
        newClient(wsClient, new ReconnectPolicy(1, 1), new PingPolicy(80, 60_000));
    client.connect(URI_ENDPOINT, AUTH);

    ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
    verify(session, timeout(1_500).atLeast(3)).sendMessage(sent.capture());
    assertThat(sent.getAllValues())
        .isNotEmpty()
        .allSatisfy(
            m ->
                assertThat(m.getPayload())
                    .contains("\"method\":\"_ping\"")
                    .doesNotContain("\"id\""));
    client.shutdown();
  }

  @Test
  void pongRefreshKeepsAliveThenSilenceClosesAndReconnects() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient);
    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(1, 1), new PingPolicy(60, 250));
    client.connect(URI_ENDPOINT, AUTH);

    long until = System.currentTimeMillis() + 600;
    while (System.currentTimeMillis() < until) {
      client.handleIncoming(session, "{\"jsonrpc\":\"2.0\",\"method\":\"_pong\"}");
      Thread.sleep(60);
    }
    verify(session, never()).close(any());

    WebSocketSession renewed = mock(WebSocketSession.class);
    when(renewed.isOpen()).thenReturn(true);
    when(renewed.getId()).thenReturn("renewed-1");
    wsClient.enqueue(CompletableFuture.completedFuture(renewed));
    verify(session, timeout(2_000)).close(CloseStatus.GOING_AWAY);
    wsClient.awaitExecute(2);
    client.shutdown();
  }

  @Test
  void pongTimeoutFromConnectKillsSessionWithoutAnyPong() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient);

    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(1, 1), new PingPolicy(60, 200));
    client.connect(URI_ENDPOINT, AUTH);

    wsClient.enqueue(ScriptedWebSocketClient.failedFuture());
    verify(session, timeout(2_000)).close(CloseStatus.GOING_AWAY);
    wsClient.awaitExecute(2);
    client.shutdown();
  }

  @Test
  void pingTickHealsAdoptedButClosedSessionBySchedulingReconnect() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient);
    JsonRpcClient client =
        newClient(wsClient, new ReconnectPolicy(1, 1), new PingPolicy(60, 60_000));
    client.connect(URI_ENDPOINT, AUTH);
    wsClient.awaitExecute(1);

    when(session.isOpen()).thenReturn(false);
    WebSocketSession renewed = mock(WebSocketSession.class);
    when(renewed.isOpen()).thenReturn(true);
    when(renewed.getId()).thenReturn("renewed-1");
    wsClient.enqueue(CompletableFuture.completedFuture(renewed));

    wsClient.awaitExecute(2);

    verify(renewed, timeout(1_000))
        .sendMessage(argThat((TextMessage m) -> m.getPayload().contains("\"method\":\"_ping\"")));
    client.notify("probe.method", null);
    verify(renewed, timeout(1_000))
        .sendMessage(
            argThat((TextMessage m) -> m.getPayload().contains("\"method\":\"probe.method\"")));
    client.shutdown();
  }
}
