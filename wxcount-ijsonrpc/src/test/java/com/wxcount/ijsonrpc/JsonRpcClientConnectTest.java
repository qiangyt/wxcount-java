/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.json.JacksonHelper;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.WebSocketClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JsonRpcClientConnectTest {

  private static final URI URI_ENDPOINT = URI.create("ws://localhost:9090/rpc");
  private static final String AUTH = "Bearer test-token";

  @Test
  void connectSuccessAssignsSessionFiresListenerAndNotifySendsPayload() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.isOpen()).thenReturn(true);
    wsClient.enqueue(CompletableFuture.completedFuture(session));
    AtomicInteger connected = new AtomicInteger();
    JsonRpcClient client =
        new JsonRpcClient(
            JacksonHelper.DEFAULT,
            new JsonRpcDispatcher(),
            Runnable::run,
            new ReconnectPolicy(1, 1),
            wsClient,
            10_000);
    client.onConnected(connected::incrementAndGet);

    client.connect(URI_ENDPOINT, AUTH);

    assertThat(connected.get()).isOne();

    client.notify("agent.register", Map.of("agentId", "a1"));
    ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
    verify(session).sendMessage(sent.capture());
    assertThat(sent.getValue().getPayload())
        .contains("\"method\":\"agent.register\"")
        .contains("\"agentId\":\"a1\"")
        .doesNotContain("\"id\"");

    client.connect(URI_ENDPOINT, AUTH);
    assertThat(wsClient.executeCount.get()).isOne();
  }

  @Test
  void retriesInBackgroundUntilConnectedAndResetsAttemptOnSuccess() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession first = mock(WebSocketSession.class);
    when(first.isOpen()).thenReturn(true);
    WebSocketSession second = mock(WebSocketSession.class);
    when(second.isOpen()).thenReturn(true);
    wsClient.enqueue(failed());
    wsClient.enqueue(failed());
    wsClient.enqueue(CompletableFuture.completedFuture(first));
    wsClient.enqueue(failed());
    wsClient.enqueue(CompletableFuture.completedFuture(second));
    ReconnectPolicy policy = mock(ReconnectPolicy.class);
    when(policy.backoffFor(anyInt())).thenReturn(1L);
    AtomicInteger connected = new AtomicInteger();
    JsonRpcClient client =
        new JsonRpcClient(
            JacksonHelper.DEFAULT,
            new JsonRpcDispatcher(),
            Runnable::run,
            policy,
            wsClient,
            10_000);
    client.onConnected(connected::incrementAndGet);

    client.connect(URI_ENDPOINT, AUTH);
    awaitExecute(wsClient, 3);
    assertThat(connected.get()).isOne();

    when(first.isOpen()).thenReturn(false);
    client.connect(URI_ENDPOINT, AUTH);
    awaitExecute(wsClient, 5);
    verify(policy, times(2)).backoffFor(1);
    verify(policy, times(1)).backoffFor(2);
    verify(policy, never()).backoffFor(3);
  }

  @Test
  void concurrentConnectIsSkippedWhileHandshakeInFlight() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    CompletableFuture<WebSocketSession> hanging = wsClient.enqueue(new CompletableFuture<>());
    AtomicInteger connected = new AtomicInteger();
    JsonRpcClient client =
        new JsonRpcClient(
            JacksonHelper.DEFAULT,
            new JsonRpcDispatcher(),
            Runnable::run,
            new ReconnectPolicy(1, 1),
            wsClient,
            10_000);
    client.onConnected(connected::incrementAndGet);
    AtomicReference<Throwable> connectorError = new AtomicReference<>();
    Thread connector =
        new Thread(
            () -> {
              try {
                client.connect(URI_ENDPOINT, AUTH);
              } catch (Throwable t) {
                connectorError.set(t);
              }
            });
    connector.start();
    awaitExecute(wsClient, 1);

    client.connect(URI_ENDPOINT, AUTH);
    assertThat(wsClient.executeCount.get()).isOne();

    hanging.complete(mock(WebSocketSession.class));
    connector.join(2_000);
    assertThat(connectorError.get()).isNull();
    assertThat(connected.get()).isOne();
  }

  @Test
  void successfulConnectCancelsPendingReconnect() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.isOpen()).thenReturn(true);
    wsClient.enqueue(failed());
    wsClient.enqueue(CompletableFuture.completedFuture(session));
    ReconnectPolicy policy = mock(ReconnectPolicy.class);
    when(policy.backoffFor(anyInt())).thenReturn(400L);
    JsonRpcClient client =
        new JsonRpcClient(
            JacksonHelper.DEFAULT,
            new JsonRpcDispatcher(),
            Runnable::run,
            policy,
            wsClient,
            10_000);

    client.connect(URI_ENDPOINT, AUTH);
    client.connect(URI_ENDPOINT, AUTH);
    assertThat(wsClient.executeCount.get()).isEqualTo(2);

    when(session.isOpen()).thenReturn(false);
    Thread.sleep(700);
    assertThat(wsClient.executeCount.get()).isEqualTo(2);
  }

  @Test
  void handshakeTimeoutCancelsInFlightHandshakeAndSchedulesRetry() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    CompletableFuture<WebSocketSession> hanging = wsClient.enqueue(new CompletableFuture<>());
    ReconnectPolicy policy = mock(ReconnectPolicy.class);

    when(policy.backoffFor(anyInt())).thenReturn(60_000L);
    JsonRpcClient client =
        new JsonRpcClient(
            JacksonHelper.DEFAULT, new JsonRpcDispatcher(), Runnable::run, policy, wsClient, 50);

    client.connect(URI_ENDPOINT, AUTH);

    assertThat(hanging.isCancelled()).isTrue();
    verify(policy).backoffFor(1);
  }

  @Test
  void connectInterruptCancelsInFlightHandshakeAndSchedulesRetry() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    CompletableFuture<WebSocketSession> hanging = wsClient.enqueue(new CompletableFuture<>());
    ReconnectPolicy policy = mock(ReconnectPolicy.class);
    when(policy.backoffFor(anyInt())).thenReturn(60_000L);
    JsonRpcClient client =
        new JsonRpcClient(
            JacksonHelper.DEFAULT,
            new JsonRpcDispatcher(),
            Runnable::run,
            policy,
            wsClient,
            10_000);
    Thread connector = new Thread(() -> client.connect(URI_ENDPOINT, AUTH));
    connector.start();
    awaitExecute(wsClient, 1);

    connector.interrupt();
    connector.join(2_000);
    assertThat(connector.isInterrupted()).isTrue();
    assertThat(hanging.isCancelled()).isTrue();
    verify(policy).backoffFor(1);
  }

  @Test
  void notifySendFailureIsWarnedNotThrown() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.isOpen()).thenReturn(true);
    doThrow(new IOException("connection closed")).when(session).sendMessage(any());
    wsClient.enqueue(CompletableFuture.completedFuture(session));
    JsonRpcClient client =
        new JsonRpcClient(
            JacksonHelper.DEFAULT,
            new JsonRpcDispatcher(),
            Runnable::run,
            new ReconnectPolicy(1, 1),
            wsClient,
            10_000);
    client.connect(URI_ENDPOINT, AUTH);

    assertThatCode(() -> client.notify("agent.register", null)).doesNotThrowAnyException();
    verify(session).sendMessage(any());
  }

  private static CompletableFuture<WebSocketSession> failed() {
    return CompletableFuture.failedFuture(new IOException("unreachable"));
  }

  private static void awaitExecute(ScriptedWebSocketClient client, int expected)
      throws InterruptedException {
    long deadline = System.currentTimeMillis() + 5_000;
    while (client.executeCount.get() < expected) {
      if (System.currentTimeMillis() > deadline) {
        throw new AssertionError(
            "expected " + expected + " handshakes, got " + client.executeCount.get());
      }
      Thread.sleep(5);
    }
  }

  private static final class ScriptedWebSocketClient implements WebSocketClient {

    private final Queue<CompletableFuture<WebSocketSession>> script = new ConcurrentLinkedQueue<>();
    final AtomicInteger executeCount = new AtomicInteger();

    CompletableFuture<WebSocketSession> enqueue(CompletableFuture<WebSocketSession> result) {
      script.add(result);
      return result;
    }

    @Override
    public CompletableFuture<WebSocketSession> execute(
        WebSocketHandler handler, WebSocketHttpHeaders headers, URI uri) {
      executeCount.incrementAndGet();
      CompletableFuture<WebSocketSession> next = script.poll();

      return next != null ? next : new CompletableFuture<>();
    }

    @Override
    public CompletableFuture<WebSocketSession> execute(
        WebSocketHandler handler, String uriTemplate, Object... uriVariables) {
      throw new UnsupportedOperationException("client only uses the headers+URI overload");
    }
  }
}
