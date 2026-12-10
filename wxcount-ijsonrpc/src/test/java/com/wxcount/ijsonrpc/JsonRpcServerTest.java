/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.json.JacksonHelper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JsonRpcServerTest {

  private JsonRpcServer newServer() {
    return new JsonRpcServer(JacksonHelper.DEFAULT);
  }

  private WebSocketSession mockSession(String key) {
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.isOpen()).thenReturn(true);
    when(session.getId()).thenReturn("sess-" + key);
    Map<String, Object> attributes = new HashMap<>();
    attributes.put(JsonRpcServerHandler.ATTR_CONNECTION_KEY, key);
    when(session.getAttributes()).thenReturn(attributes);
    return session;
  }

  private WebSocketSession openSession(JsonRpcServer server, String key) throws Exception {
    WebSocketSession session = mockSession(key);
    server.handler().afterConnectionEstablished(session);
    return session;
  }

  private void pushMessage(JsonRpcServer server, WebSocketSession session, String payload)
      throws Exception {
    server.handler().handleMessage(session, new TextMessage(payload));
  }

  private static void assertFailsWithCode(
      CompletableFuture<JsonRpcResponse> future, IjsonrpcErrorCode expected) {
    assertThatThrownBy(future::join)
        .hasCauseInstanceOf(JsonRpcException.class)
        .satisfies(
            t -> assertThat(((JsonRpcException) t.getCause()).getErrorCode()).isEqualTo(expected));
  }

  @Test
  void invokeRegistersPendingAndSends() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = openSession(server, "agent-1");
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "slot.acquire", null, Duration.ofSeconds(5));
    assertThat(f).isNotDone();
    ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
    verify(session).sendMessage(sent.capture());
    assertThat(sent.getValue().getPayload()).contains("slot.acquire").contains("\"id\":1");
  }

  @Test
  void invokeOnMissingConnectionFailsImmediately() {
    JsonRpcServer server = newServer();
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("ghost", "x.y", null, Duration.ofSeconds(1));
    assertFailsWithCode(f, IjsonrpcErrorCode.CONNECTION_FAILED);
  }

  @Test
  void disconnectFailsInflight() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = openSession(server, "agent-1");
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofSeconds(30));
    server.handler().afterConnectionClosed(session, CloseStatus.NORMAL);
    assertFailsWithCode(f, IjsonrpcErrorCode.CONNECTION_FAILED);
  }

  @Test
  void reRegisterSupersedingFailsOldPending() throws Exception {
    JsonRpcServer server = newServer();
    openSession(server, "agent-1");
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofSeconds(30));
    openSession(server, "agent-1");
    assertThat(f).isCompletedExceptionally();
  }

  @Test
  void staleSessionCloseKeepsSupersedingRegistration() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession oldSession = openSession(server, "agent-1");
    WebSocketSession newSession = openSession(server, "agent-1");
    server.handler().afterConnectionClosed(oldSession, CloseStatus.NORMAL);
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofSeconds(30));
    ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
    verify(newSession).sendMessage(sent.capture());
    assertThat(sent.getValue().getPayload()).contains("\"id\":1");
    assertThat(f).isNotDone();
  }

  @Test
  void staleSessionLateResponseGoesToLateResultNotNewPending() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession oldSession = openSession(server, "agent-1");
    WebSocketSession newSession = openSession(server, "agent-1");
    AtomicReference<JsonRpcResponse> late = new AtomicReference<>();
    server.setLateResultHandler((key, resp) -> late.set(resp));
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofSeconds(30));
    pushMessage(server, oldSession, "{\"jsonrpc\":\"2.0\",\"result\":\"stale\",\"id\":1}");
    assertThat(f).isNotDone();
    assertThat(late.get()).isNotNull();
    assertThat(late.get().id()).isEqualTo(1L);
    pushMessage(server, newSession, "{\"jsonrpc\":\"2.0\",\"result\":\"fresh\",\"id\":1}");
    assertThat(f).isCompleted();
    assertThat(f.join().result()).isEqualTo("fresh");
  }

  @Test
  void notifyRoutesToListener() throws Exception {
    JsonRpcServer server = newServer();
    AtomicReference<String> receivedKey = new AtomicReference<>();
    AtomicReference<JsonRpcRequest> received = new AtomicReference<>();
    server.onNotify(
        (key, request) -> {
          receivedKey.set(key);
          received.set(request);
        });
    WebSocketSession session = openSession(server, "agent-1");
    pushMessage(
        server,
        session,
        "{\"jsonrpc\":\"2.0\",\"method\":\"agent.register\",\"params\":{\"agentId\":\"a-1\"}}");
    assertThat(received.get()).isNotNull();
    assertThat(receivedKey.get()).isEqualTo("agent-1");
    assertThat(received.get().method()).isEqualTo("agent.register");
  }

  @Test
  void notifyWhoseParamsContainResultKeywordStillRoutesToListener() throws Exception {
    JsonRpcServer server = newServer();
    AtomicReference<JsonRpcRequest> received = new AtomicReference<>();
    server.onNotify((key, request) -> received.set(request));
    WebSocketSession session = openSession(server, "agent-1");
    pushMessage(
        server,
        session,
        "{\"jsonrpc\":\"2.0\",\"method\":\"agent.register\",\"params\":{\"result\":\"embedded\"}}");
    assertThat(received.get()).isNotNull();
    assertThat(received.get().method()).isEqualTo("agent.register");
  }

  @Test
  void notifyWithoutListenerIsDropped() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = openSession(server, "agent-1");
    pushMessage(
        server, session, "{\"jsonrpc\":\"2.0\",\"method\":\"agent.register\",\"params\":{}}");
    assertThat(server.invoke("agent-1", "x.y", null, Duration.ofSeconds(1))).isNotDone();
  }

  @Test
  void callRequestFromClientIsIgnored() throws Exception {
    JsonRpcServer server = newServer();
    AtomicReference<JsonRpcRequest> received = new AtomicReference<>();
    server.onNotify((key, request) -> received.set(request));
    WebSocketSession session = openSession(server, "agent-1");
    pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"method\":\"x.y\",\"params\":{},\"id\":9}");
    assertThat(received.get()).isNull();
  }

  @Test
  void lateResponseGoesToLateResultHandler() throws Exception {
    JsonRpcServer server = newServer();
    AtomicReference<JsonRpcResponse> late = new AtomicReference<>();
    server.setLateResultHandler((key, resp) -> late.set(resp));
    WebSocketSession session = openSession(server, "agent-1");
    pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"result\":\"late\",\"id\":42}");
    assertThat(late.get()).isNotNull();
    assertThat(late.get().id()).isEqualTo(42L);
  }

  @Test
  void responseAfterTimeoutGoesToLateResultHandler() throws Exception {
    JsonRpcServer server = newServer();
    AtomicReference<JsonRpcResponse> late = new AtomicReference<>();
    server.setLateResultHandler((key, resp) -> late.set(resp));
    WebSocketSession session = openSession(server, "agent-1");
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofMillis(50));
    assertFailsWithCode(f, IjsonrpcErrorCode.INVOKE_TIMEOUT);
    pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"result\":\"late\",\"id\":1}");
    assertThat(late.get()).isNotNull();
    assertThat(late.get().id()).isEqualTo(1L);
  }

  @Test
  void invokeTimeoutFailsFuture() throws Exception {
    JsonRpcServer server = newServer();
    openSession(server, "agent-1");
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofMillis(50));
    assertFailsWithCode(f, IjsonrpcErrorCode.INVOKE_TIMEOUT);
  }

  @Test
  void concurrentInvokeSendsAreSerialized() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = mockSession("agent-1");
    AtomicBoolean sending = new AtomicBoolean(false);
    doAnswer(
            inv -> {
              if (!sending.compareAndSet(false, true)) {
                throw new IllegalStateException("TEXT message pending");
              }
              try {
                Thread.sleep(10);
                return null;
              } finally {
                sending.set(false);
              }
            })
        .when(session)
        .sendMessage(any(TextMessage.class));
    server.handler().afterConnectionEstablished(session);

    int invokes = 16;
    ExecutorService pool = Executors.newFixedThreadPool(invokes);
    CountDownLatch start = new CountDownLatch(1);
    List<CompletableFuture<JsonRpcResponse>> futures =
        Collections.synchronizedList(new ArrayList<>());
    try {
      List<Future<?>> workers = new ArrayList<>();
      for (int i = 0; i < invokes; i++) {
        workers.add(
            pool.submit(
                () -> {
                  start.await();
                  futures.add(server.invoke("agent-1", "x.y", null, Duration.ofSeconds(30)));
                  return null;
                }));
      }
      start.countDown();
      for (Future<?> worker : workers) {
        worker.get(5, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }

    assertThat(futures).hasSize(invokes);
    for (CompletableFuture<JsonRpcResponse> f : futures) {

      assertThat(f).isNotDone();
    }
    ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
    verify(session, times(invokes)).sendMessage(sent.capture());
    List<Long> sentIds =
        sent.getAllValues().stream()
            .map(m -> server.codec().decodeRequest(m.getPayload()).id())
            .toList();

    assertThat(sentIds)
        .containsExactlyInAnyOrderElementsOf(LongStream.rangeClosed(1, invokes).boxed().toList());
  }
}
