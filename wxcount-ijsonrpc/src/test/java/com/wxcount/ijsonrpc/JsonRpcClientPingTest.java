/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.json.JacksonHelper;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JsonRpcClientPingTest {

  private static final URI URI_ENDPOINT = URI.create("ws://localhost:9090/rpc");
  private static final String AUTH = "Bearer test-token";
  private static final String PONG_FRAME = "{\"jsonrpc\":\"2.0\",\"method\":\"_pong\"}";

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

  private WebSocketSession openSession(ScriptedWebSocketClient wsClient, String id) {
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.isOpen()).thenReturn(true);
    when(session.getId()).thenReturn(id);
    wsClient.enqueue(CompletableFuture.completedFuture(session));
    return session;
  }

  @Test
  void pingLoopSendsPingNotificationsWithoutId() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient, "sess-1");
    JsonRpcClient client =
        newClient(wsClient, new ReconnectPolicy(1, 1), new PingPolicy(80, 60_000));
    client.connect(URI_ENDPOINT, AUTH);

    ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
    verify(session, timeout(4_000).atLeast(3)).sendMessage(sent.capture());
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
    WebSocketSession session = openSession(wsClient, "sess-1");
    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(1, 1), new PingPolicy(50, 500));

    AtomicBoolean autoPong = new AtomicBoolean(true);
    CountDownLatch pingsSent = new CountDownLatch(16);
    doAnswer(
            inv -> {
              String payload = ((TextMessage) inv.getArgument(0)).getPayload();
              if (payload.contains("\"method\":\"_ping\"")) {
                pingsSent.countDown();
                if (autoPong.get()) {
                  client.handleIncoming(session, PONG_FRAME);
                }
              }
              return null;
            })
        .when(session)
        .sendMessage(any(TextMessage.class));
    client.connect(URI_ENDPOINT, AUTH);

    assertThat(pingsSent.await(5, TimeUnit.SECONDS)).as("ping loop stays alive with pong").isTrue();
    verify(session, never()).close(any());

    WebSocketSession renewed = mock(WebSocketSession.class);
    when(renewed.isOpen()).thenReturn(true);
    when(renewed.getId()).thenReturn("renewed-1");
    wsClient.enqueue(CompletableFuture.completedFuture(renewed));
    autoPong.set(false);
    verify(session, timeout(5_000)).close(CloseStatus.GOING_AWAY);
    wsClient.awaitExecute(2);
    client.shutdown();
  }

  @Test
  void pongTimeoutFromConnectKillsSessionWithoutAnyPong() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient, "sess-1");

    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(1, 1), new PingPolicy(60, 200));
    client.connect(URI_ENDPOINT, AUTH);

    wsClient.enqueue(ScriptedWebSocketClient.failedFuture());
    verify(session, timeout(5_000)).close(CloseStatus.GOING_AWAY);
    wsClient.awaitExecute(2);
    client.shutdown();
  }

  @Test
  void pingTickHealsAdoptedButClosedSessionBySchedulingReconnect() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient, "sess-1");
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

  @Test
  void pongIsNotQueuedBehindBusinessTasks() throws Exception {

    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient, "sess-1");
    List<Runnable> queued = new ArrayList<>();
    JsonRpcClient client =
        new JsonRpcClient(
            JacksonHelper.DEFAULT,
            new JsonRpcDispatcher(),
            queued::add,
            new ReconnectPolicy(1, 1),
            new PingPolicy(50, 600),
            wsClient,
            10_000);
    JsonRpcClientHandler handler = new JsonRpcClientHandler(client, queued::add);
    client.connect(URI_ENDPOINT, AUTH);

    handler.handleTextMessage(
        session, new TextMessage("{\"jsonrpc\":\"2.0\",\"method\":\"slot.exec\",\"id\":1}"));
    assertThat(queued).hasSize(1);

    for (int i = 0; i < 24; i++) {
      handler.handleTextMessage(session, new TextMessage(PONG_FRAME));
      Thread.sleep(50);
    }
    assertThat(queued).as("pong never queued into business executor").hasSize(1);

    verify(session, never()).close(any());
    assertThat(wsClient.executeCount.get()).isOne();
    client.shutdown();
  }

  @Test
  void stalePongFromSupersededSessionDoesNotRefreshAliveClock() throws Exception {

    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession first = openSession(wsClient, "first-1");
    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(1, 1), new PingPolicy(50, 600));
    client.connect(URI_ENDPOINT, AUTH);
    WebSocketSession renewed = openSession(wsClient, "renewed-1");
    JsonRpcClientHandler handler = new JsonRpcClientHandler(client, Runnable::run);

    handler.afterConnectionClosed(first, CloseStatus.NORMAL);
    wsClient.awaitExecute(2);

    for (int i = 0; i < 24; i++) {
      client.handleIncoming(first, PONG_FRAME);
      Thread.sleep(50);
    }

    verify(renewed, timeout(5_000)).close(CloseStatus.GOING_AWAY);
    client.shutdown();
  }
}
