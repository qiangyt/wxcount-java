/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.common.json.JacksonHelper;
import java.io.IOException;
import java.net.URI;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JsonRpcClientDisconnectTest {

  private static final URI URI_ENDPOINT = URI.create("ws://localhost:9090/rpc");
  private static final String AUTH = "Bearer test-token";

  private JsonRpcClient newClient(ScriptedWebSocketClient wsClient, ReconnectPolicy policy) {
    return new JsonRpcClient(
        JacksonHelper.DEFAULT,
        new JsonRpcDispatcher(),
        Runnable::run,
        policy,
        PingPolicy.DEFAULT,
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
  void connectionClosedClearsSessionAndSchedulesReconnect() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient, "sess-1");
    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(1, 1));
    client.connect(URI_ENDPOINT, AUTH);
    wsClient.awaitExecute(1);

    wsClient.enqueue(ScriptedWebSocketClient.failedFuture());
    new JsonRpcClientHandler(client, Runnable::run)
        .afterConnectionClosed(session, CloseStatus.GOING_AWAY);
    wsClient.awaitExecute(2);

    assertThatCode(() -> client.notify("probe.method", null)).doesNotThrowAnyException();
    verify(session, never()).sendMessage(any());
    client.shutdown();
  }

  @Test
  void transportErrorAndCloseDoubleCallbackFinalizeOnlyOnce() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient, "sess-1");

    ReconnectPolicy policy = mock(ReconnectPolicy.class);
    when(policy.backoffFor(anyInt())).thenReturn(1L);
    JsonRpcClient client = newClient(wsClient, policy);
    client.connect(URI_ENDPOINT, AUTH);
    wsClient.awaitExecute(1);

    wsClient.enqueue(new CompletableFuture<>());
    JsonRpcClientHandler handler = new JsonRpcClientHandler(client, Runnable::run);
    handler.handleTransportError(session, new IOException("connection reset"));
    wsClient.awaitExecute(2);

    handler.afterConnectionClosed(session, CloseStatus.GOING_AWAY);
    verify(policy, times(1)).backoffFor(anyInt());
    assertThat(wsClient.executeCount.get()).as("error + close 双回调只收尾一次").isEqualTo(2);
    client.shutdown();
  }

  @Test
  void staleCloseAfterReconnectDoesNotDisturbNewConnection() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession oldSession = openSession(wsClient, "sess-old");
    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(1, 1));
    client.connect(URI_ENDPOINT, AUTH);
    wsClient.awaitExecute(1);

    WebSocketSession newSession = openSession(wsClient, "sess-new");
    JsonRpcClientHandler handler = new JsonRpcClientHandler(client, Runnable::run);
    handler.afterConnectionClosed(oldSession, CloseStatus.GOING_AWAY);
    wsClient.awaitExecute(2);

    handler.afterConnectionClosed(oldSession, CloseStatus.GOING_AWAY);
    Thread.sleep(150);
    assertThat(wsClient.executeCount.get()).isEqualTo(2);
    verify(newSession, never()).close(any());
    client.notify("probe.method", null);
    verify(newSession).sendMessage(any());
    client.shutdown();
  }

  @Test
  void closeEventWithoutAdoptedSessionIsIgnored() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(1, 1));

    new JsonRpcClientHandler(client, Runnable::run)
        .afterConnectionClosed(mock(WebSocketSession.class), CloseStatus.NORMAL);
    Thread.sleep(150);
    assertThat(wsClient.executeCount.get()).isZero();
    client.shutdown();
  }

  @Test
  void shutdownClosesSessionRejectsConnectAndIsIdempotent() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient, "sess-1");
    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(1, 1));
    client.connect(URI_ENDPOINT, AUTH);
    wsClient.awaitExecute(1);

    client.shutdown();
    verify(session, timeout(1_000)).close(CloseStatus.GOING_AWAY);
    assertThatThrownBy(() -> client.connect(URI_ENDPOINT, AUTH))
        .isInstanceOf(InternalErrorException.class);

    assertThatCode(() -> client.shutdown()).doesNotThrowAnyException();
    new JsonRpcClientHandler(client, Runnable::run)
        .afterConnectionClosed(session, CloseStatus.GOING_AWAY);
    Thread.sleep(150);
    assertThat(wsClient.executeCount.get()).isOne();
  }

  @Test
  void handshakeCompletedAfterShutdownIsDiscarded() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    CompletableFuture<WebSocketSession> hanging = wsClient.enqueue(new CompletableFuture<>());
    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(60_000, 60_000));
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
    wsClient.awaitExecute(1);

    client.shutdown();
    WebSocketSession established = mock(WebSocketSession.class);
    when(established.getId()).thenReturn("late");
    hanging.complete(established);
    connector.join(2_000);
    assertThat(connectorError.get()).isNull();
    verify(established).close(CloseStatus.GOING_AWAY);

    client.notify("probe.method", null);
    verify(established, never()).sendMessage(any());
  }

  @Test
  void deadOnArrivalHandshakeIsNotAdoptedAndRetries() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();

    WebSocketSession dead = mock(WebSocketSession.class);
    when(dead.isOpen()).thenReturn(false);
    when(dead.getId()).thenReturn("dead-1");
    wsClient.enqueue(CompletableFuture.completedFuture(dead));
    WebSocketSession renewed = openSession(wsClient, "renewed-1");

    CountDownLatch connectedOnce = new CountDownLatch(1);
    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(1, 1));
    client.onConnected(connectedOnce::countDown);
    client.connect(URI_ENDPOINT, AUTH);
    wsClient.awaitExecute(2);
    assertThat(connectedOnce.await(2, TimeUnit.SECONDS))
        .as("DOA not adopted, retry establishes the renewed session")
        .isTrue();

    verify(dead, never()).sendMessage(any());
    client.notify("probe.method", null);
    verify(renewed).sendMessage(any());
    client.shutdown();
  }

  @Test
  void closeAtEarliestPointAfterConnectSuccessStillReconnects() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient, "sess-1");
    WebSocketSession renewed = openSession(wsClient, "renewed-1");
    CountDownLatch connectedTwice = new CountDownLatch(2);
    AtomicBoolean firstFire = new AtomicBoolean(true);
    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(1, 1));

    client.onConnected(
        () -> {
          connectedTwice.countDown();
          if (firstFire.compareAndSet(true, false)) {
            new JsonRpcClientHandler(client, Runnable::run)
                .afterConnectionClosed(session, CloseStatus.NORMAL);
          }
        });
    client.connect(URI_ENDPOINT, AUTH);
    wsClient.awaitExecute(2);
    assertThat(connectedTwice.await(2, TimeUnit.SECONDS))
        .as("close right after connect success must still lead to reconnect")
        .isTrue();

    client.notify("probe.method", null);
    verify(renewed).sendMessage(any());
    client.shutdown();
  }

  @Test
  void reconnectDuringBlockedOnConnectedCallbackProceeds() throws Exception {

    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = openSession(wsClient, "sess-1");
    WebSocketSession renewed = openSession(wsClient, "renewed-1");
    CountDownLatch callbackEntered = new CountDownLatch(1);
    CountDownLatch releaseCallback = new CountDownLatch(1);
    CountDownLatch connectedTwice = new CountDownLatch(2);
    JsonRpcClient client = newClient(wsClient, new ReconnectPolicy(1, 1));
    client.onConnected(
        () -> {
          connectedTwice.countDown();
          if (callbackEntered.getCount() > 0) {
            callbackEntered.countDown();

            new JsonRpcClientHandler(client, Runnable::run)
                .afterConnectionClosed(session, CloseStatus.NORMAL);
            try {
              releaseCallback.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
            }
          }
        });
    client.connect(URI_ENDPOINT, AUTH);
    assertThat(callbackEntered.await(2, TimeUnit.SECONDS)).isTrue();

    wsClient.awaitExecute(2);
    releaseCallback.countDown();
    assertThat(connectedTwice.await(2, TimeUnit.SECONDS))
        .as("reconnect scheduled during blocked onConnected must complete a new handshake")
        .isTrue();
    client.notify("probe.method", null);
    verify(renewed).sendMessage(any());
    client.shutdown();
  }
}
