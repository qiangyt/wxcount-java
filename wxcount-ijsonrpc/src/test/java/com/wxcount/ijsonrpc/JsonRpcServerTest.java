/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.common.json.JacksonHelper;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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

  private WebSocketSession mockAnonymousSession() {
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.getId()).thenReturn("anon");
    when(session.getAttributes()).thenReturn(new HashMap<>());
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

    assertFailsWithCode(f, IjsonrpcErrorCode.NO_CONNECTION);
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
    AtomicReference<String> lateCorrelation = new AtomicReference<>("<unset>");
    server.setLateResultHandler(
        (key, correlation, resp) -> {
          late.set(resp);
          lateCorrelation.set(correlation);
        });
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofSeconds(30));
    pushMessage(server, oldSession, "{\"jsonrpc\":\"2.0\",\"result\":\"stale\",\"id\":1}");
    assertThat(f).isNotDone();
    assertThat(late.get()).isNotNull();
    assertThat(late.get().id()).isEqualTo(1L);
    assertThat(lateCorrelation.get()).as("旧 session 的响应不得带走新连接的关联号").isNull();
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
    server.setLateResultHandler((key, correlation, resp) -> late.set(resp));
    WebSocketSession session = openSession(server, "agent-1");
    pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"result\":\"late\",\"id\":42}");
    assertThat(late.get()).isNotNull();
    assertThat(late.get().id()).isEqualTo(42L);
  }

  @Test
  void responseAfterTimeoutGoesToLateResultHandler() throws Exception {
    JsonRpcServer server = newServer();
    AtomicReference<JsonRpcResponse> late = new AtomicReference<>();
    AtomicReference<String> lateCorrelation = new AtomicReference<>("<unset>");
    server.setLateResultHandler(
        (key, correlation, resp) -> {
          late.set(resp);
          lateCorrelation.set(correlation);
        });
    WebSocketSession session = openSession(server, "agent-1");
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofMillis(50));
    assertFailsWithCode(f, IjsonrpcErrorCode.INVOKE_TIMEOUT);
    pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"result\":\"late\",\"id\":1}");
    assertThat(late.get()).isNotNull();
    assertThat(late.get().id()).isEqualTo(1L);
    assertThat(lateCorrelation.get()).as("未带 correlation 的 invoke（旧 4 参重载）迟到响应不可关联").isNull();
  }

  @Test
  void correlatedLateResponseCarriesRegisteredCorrelation() throws Exception {
    JsonRpcServer server = newServer();
    AtomicReference<String> lateKey = new AtomicReference<>();
    AtomicReference<String> lateCorrelation = new AtomicReference<>();
    AtomicReference<JsonRpcResponse> late = new AtomicReference<>();
    server.setLateResultHandler(
        (key, correlation, resp) -> {
          lateKey.set(key);
          lateCorrelation.set(correlation);
          late.set(resp);
        });
    WebSocketSession session = openSession(server, "agent-1");
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "slot.acquire", null, Duration.ofMillis(50), "op-Xg5z");
    assertFailsWithCode(f, IjsonrpcErrorCode.INVOKE_TIMEOUT);
    pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"result\":\"late\",\"id\":1}");
    assertThat(lateCorrelation.get()).isEqualTo("op-Xg5z");
    assertThat(lateKey.get()).isEqualTo("agent-1");
    assertThat(late.get().id()).isEqualTo(1L);
  }

  @Test
  void correlatedInvokeCompletingNormallyClearsCorrelation() throws Exception {
    JsonRpcServer server = newServer();
    AtomicInteger fired = new AtomicInteger();
    AtomicReference<String> lateCorrelation = new AtomicReference<>("<unset>");
    server.setLateResultHandler(
        (key, correlation, resp) -> {
          fired.incrementAndGet();
          lateCorrelation.set(correlation);
        });
    WebSocketSession session = openSession(server, "agent-1");
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofSeconds(30), "op-1");
    pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"result\":\"ok\",\"id\":1}");
    assertThat(f).isCompleted();
    assertThat(fired.get()).as("正常完成不触发迟到钩子").isZero();
    pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"result\":\"ok\",\"id\":1}");
    assertThat(fired.get()).as("重复响应触发迟到钩子").isEqualTo(1);
    assertThat(lateCorrelation.get()).as("完成时关联已清除，重复响应不可关联").isNull();
  }

  @Test
  void correlationDiesWithConnection() throws Exception {
    JsonRpcServer server = newServer();
    AtomicReference<String> lateCorrelation = new AtomicReference<>("<unset>");
    server.setLateResultHandler((key, correlation, resp) -> lateCorrelation.set(correlation));
    WebSocketSession oldSession = openSession(server, "agent-1");
    server.invoke("agent-1", "x.y", null, Duration.ofSeconds(30), "op-doomed");
    server.handler().afterConnectionClosed(oldSession, CloseStatus.NORMAL);
    pushMessage(server, oldSession, "{\"jsonrpc\":\"2.0\",\"result\":\"late\",\"id\":1}");
    assertThat(lateCorrelation.get()).isNull();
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

  @Test
  void sendResultAckEmitsAckNotifyCarryingAckId() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = openSession(server, "agent-1");

    server.sendResultAck("agent-1", "op-Xg5z");

    ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
    verify(session).sendMessage(sent.capture());
    JsonRpcRequest frame = server.codec().decodeRequest(sent.getValue().getPayload());
    assertThat(frame.method()).isEqualTo("_ack");
    assertThat(frame.isNotification())
        .as("ack must be a notification (no pending/timeout)")
        .isTrue();
    assertThat(frame.params()).isEqualTo(Map.of("ackId", "op-Xg5z"));
  }

  @Test
  void sendResultAckWithoutConnectionDoesNotThrow() {
    JsonRpcServer server = newServer();
    assertThatCode(() -> server.sendResultAck("ghost", "op-1")).doesNotThrowAnyException();
  }

  @Test
  void sendResultAckSendFailureOnlyWarnsNotThrows() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = mockSession("agent-1");
    doThrow(new IOException("connection closed")).when(session).sendMessage(any(TextMessage.class));
    server.handler().afterConnectionEstablished(session);

    assertThatCode(() -> server.sendResultAck("agent-1", "op-1")).doesNotThrowAnyException();
  }

  @Test
  void disconnectListenerFiresWithKeyAndCloseStatus() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = openSession(server, "agent-1");
    List<String> keys = new CopyOnWriteArrayList<>();
    List<CloseStatus> statuses = new CopyOnWriteArrayList<>();
    server.onDisconnect(
        (key, status) -> {
          keys.add(key);
          statuses.add(status);
        });

    server.handler().afterConnectionClosed(session, CloseStatus.GOING_AWAY);

    assertThat(keys).containsExactly("agent-1");
    assertThat(statuses).containsExactly(CloseStatus.GOING_AWAY);
  }

  @Test
  void supersededCloseDoesNotFireDisconnectListener() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession oldSession = openSession(server, "agent-1");
    WebSocketSession newSession = openSession(server, "agent-1");
    AtomicInteger fired = new AtomicInteger();
    server.onDisconnect((key, status) -> fired.incrementAndGet());

    server.handler().afterConnectionClosed(oldSession, CloseStatus.NORMAL);

    assertThat(fired.get()).isZero();

    assertThat(server.invoke("agent-1", "x.y", null, Duration.ofSeconds(30))).isNotDone();
    verify(newSession, never()).close(any(CloseStatus.class));
  }

  @Test
  void disconnectWithoutListenerDoesNotThrow() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = openSession(server, "agent-1");

    assertThatCode(() -> server.handler().afterConnectionClosed(session, CloseStatus.NORMAL))
        .doesNotThrowAnyException();
  }

  @Test
  void throwingDisconnectListenerIsContainedToWarn() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = openSession(server, "agent-1");
    server.onDisconnect(
        (key, status) -> {
          throw new IllegalStateException("host listener bug");
        });

    assertThatCode(() -> server.handler().afterConnectionClosed(session, CloseStatus.NORMAL))
        .doesNotThrowAnyException();
  }

  @Test
  void malformedFrameIsDroppedAndConnectionKeepsProcessing() throws Exception {
    JsonRpcServer server = newServer();
    AtomicReference<JsonRpcRequest> received = new AtomicReference<>();
    server.onNotify((key, request) -> received.set(request));
    WebSocketSession session = openSession(server, "agent-1");

    assertThatCode(() -> pushMessage(server, session, "not-json-at-all"))
        .doesNotThrowAnyException();
    assertThat(received.get()).isNull();

    pushMessage(
        server,
        session,
        "{\"jsonrpc\":\"2.0\",\"method\":\"agent.register\",\"params\":{\"agentId\":\"a-1\"}}");
    assertThat(received.get()).as("connection still usable after malformed frame").isNotNull();
    assertThat(received.get().method()).isEqualTo("agent.register");
  }

  @Test
  void literalNullPayloadIsDroppedWithoutThrowing() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = openSession(server, "agent-1");

    assertThatCode(() -> pushMessage(server, session, "null")).doesNotThrowAnyException();

    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofSeconds(30));
    assertThat(f).isNotDone();
  }

  @Test
  void overlongMalformedFrameLogsSummaryWithoutRawPayload() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = openSession(server, "agent-1");
    Logger handlerLogger = (Logger) LoggerFactory.getLogger(JsonRpcServerHandler.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    handlerLogger.addAppender(appender);
    try {
      String overlong = "not-json-".repeat(55) + "TAILMARKERZZZ";
      assertThatCode(() -> pushMessage(server, session, overlong)).doesNotThrowAnyException();

      String warn =
          appender.list.stream()
              .map(ILoggingEvent::getFormattedMessage)
              .filter(m -> m.contains("inbound message failed"))
              .findFirst()
              .orElseThrow(() -> new AssertionError("bad frame must warn"));
      assertThat(warn)
          .contains("method=?")
          .contains("length=508")
          .doesNotContain("TAILMARKERZZZ")
          .doesNotContain(overlong);
    } finally {
      handlerLogger.detachAppender(appender);
    }
  }

  @Test
  void staleSessionNotifyIsDroppedNotRoutedToListener() throws Exception {
    JsonRpcServer server = newServer();
    AtomicInteger received = new AtomicInteger();
    server.onNotify((key, request) -> received.incrementAndGet());
    WebSocketSession oldSession = openSession(server, "agent-1");
    WebSocketSession newSession = openSession(server, "agent-1");

    pushMessage(
        server, oldSession, "{\"jsonrpc\":\"2.0\",\"method\":\"agent.register\",\"params\":{}}");
    assertThat(received.get()).as("旧 session 的 notify 不得冒泡宿主").isZero();

    pushMessage(
        server, newSession, "{\"jsonrpc\":\"2.0\",\"method\":\"agent.register\",\"params\":{}}");
    assertThat(received.get()).as("新 session 的 notify 正常路由").isEqualTo(1);
  }

  @Test
  void reRegisterActivelyClosesSupersededSession() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession oldSession = openSession(server, "agent-1");
    openSession(server, "agent-1");
    verify(oldSession).close(CloseStatus.GOING_AWAY);
  }

  @Test
  void transportErrorFinalizesDisconnectIdempotently() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = openSession(server, "agent-1");
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofSeconds(30));
    List<CloseStatus> statuses = new CopyOnWriteArrayList<>();
    server.onDisconnect((key, status) -> statuses.add(status));

    server.handler().handleTransportError(session, new IOException("broken pipe"));

    assertFailsWithCode(f, IjsonrpcErrorCode.CONNECTION_FAILED);
    assertThat(statuses).containsExactly(CloseStatus.SERVER_ERROR);

    server.handler().afterConnectionClosed(session, CloseStatus.NORMAL);
    assertThat(statuses).as("close 回调后到不得二次收尾").hasSize(1);
  }

  @Test
  void transportErrorOnUnregisteredSessionDoesNotThrow() {
    JsonRpcServer server = newServer();
    WebSocketSession session = mockAnonymousSession();
    assertThatCode(() -> server.handler().handleTransportError(session, new IOException("x")))
        .doesNotThrowAnyException();
  }

  @Test
  void establishWithoutKeyWarnsAndDoesNotRegister() {
    JsonRpcServer server = newServer();
    WebSocketSession session = mockAnonymousSession();
    Logger handlerLogger = (Logger) LoggerFactory.getLogger(JsonRpcServerHandler.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    handlerLogger.addAppender(appender);
    try {
      assertThatCode(() -> server.handler().afterConnectionEstablished(session))
          .doesNotThrowAnyException();

      String warn =
          appender.list.stream()
              .map(ILoggingEvent::getFormattedMessage)
              .filter(m -> m.contains("connection established without key"))
              .findFirst()
              .orElseThrow(() -> new AssertionError("keyless establish must warn"));
      assertThat(warn).contains("sessionId=anon");
    } finally {
      handlerLogger.detachAppender(appender);
    }
  }

  @Test
  void closeOfUnregisteredSessionIsIgnoredQuietly() {
    JsonRpcServer server = newServer();
    WebSocketSession session = mockAnonymousSession();
    Logger handlerLogger = (Logger) LoggerFactory.getLogger(JsonRpcServerHandler.class);
    ch.qos.logback.classic.Level oldLevel = handlerLogger.getLevel();
    handlerLogger.setLevel(ch.qos.logback.classic.Level.DEBUG);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    handlerLogger.addAppender(appender);
    try {
      assertThatCode(() -> server.handler().afterConnectionClosed(session, CloseStatus.NORMAL))
          .doesNotThrowAnyException();

      String debug =
          appender.list.stream()
              .map(ILoggingEvent::getFormattedMessage)
              .filter(m -> m.contains("closed unregistered connection"))
              .findFirst()
              .orElseThrow(() -> new AssertionError("unregistered close must debug"));
      assertThat(debug).contains("sessionId=anon");
    } finally {
      handlerLogger.detachAppender(appender);
      handlerLogger.setLevel(oldLevel);
    }
  }

  @Test
  void summarizeFallsBackToExceptionClassNameWhenMessageMissing() {
    assertThat(JsonRpcServerHandler.summarize(new NullPointerException()))
        .isEqualTo("NullPointerException");
    assertThat(JsonRpcServerHandler.summarize(new IllegalStateException(" ")))
        .isEqualTo("IllegalStateException");
  }

  @Test
  void invokeRejectsInvalidArgumentsBeforeRegistration() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession session = openSession(server, "agent-1");

    assertThatThrownBy(() -> server.invoke("agent-1", "x.y", null, (Duration) null))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> server.invoke("agent-1", "x.y", null, Duration.ZERO))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> server.invoke("agent-1", "x.y", null, Duration.ofMillis(-5)))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> server.invoke("agent-1", null, null, Duration.ofSeconds(1)))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> server.invoke("agent-1", " ", null, Duration.ofSeconds(1)))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> server.invoke(null, "x.y", null, Duration.ofSeconds(1)))
        .isInstanceOf(BadRequestException.class);
    verify(session, never()).sendMessage(any());
  }

  @Test
  void completedInvokeCancelsPendingTimeoutTask() throws Exception {
    JsonRpcServer server = newServer();
    Logger serverLogger = (Logger) LoggerFactory.getLogger(JsonRpcServer.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    serverLogger.addAppender(appender);
    try {
      WebSocketSession session = openSession(server, "agent-1");
      CompletableFuture<JsonRpcResponse> f =
          server.invoke("agent-1", "x.y", null, Duration.ofMillis(300));
      pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"result\":\"ok\",\"id\":1}");
      assertThat(f).isCompleted();

      Thread.sleep(1_000);
      assertThat(appender.list).noneMatch(e -> e.getFormattedMessage().contains("invoke timeout"));
    } finally {
      serverLogger.detachAppender(appender);
    }
  }

  @Test
  void shutdownClosesConnectionsFailsInflightAndIsIdempotent() throws Exception {
    JsonRpcServer server = newServer();
    WebSocketSession s1 = openSession(server, "agent-1");
    WebSocketSession s2 = openSession(server, "agent-2");
    CompletableFuture<JsonRpcResponse> f =
        server.invoke("agent-1", "x.y", null, Duration.ofSeconds(30));
    List<CloseStatus> statuses = new CopyOnWriteArrayList<>();
    server.onDisconnect((key, status) -> statuses.add(status));

    server.shutdown();

    assertFailsWithCode(f, IjsonrpcErrorCode.CONNECTION_FAILED);
    verify(s1).close(CloseStatus.GOING_AWAY);
    verify(s2).close(CloseStatus.GOING_AWAY);
    assertThat(statuses).hasSize(2).containsOnly(CloseStatus.GOING_AWAY);
    assertFailsWithCode(
        server.invoke("agent-1", "x.y", null, Duration.ofSeconds(1)),
        IjsonrpcErrorCode.NO_CONNECTION);

    assertThatCode(server::shutdown).as("幂等").doesNotThrowAnyException();
    assertThatThrownBy(() -> server.handler().afterConnectionEstablished(mockSession("agent-3")))
        .isInstanceOf(InternalErrorException.class);
  }

  @Test
  void correlationExpiresAfterGraceWindowPostTimeout() throws Exception {
    JsonRpcServer server =
        new JsonRpcServer(JacksonHelper.DEFAULT, Duration.ofSeconds(30), Duration.ofSeconds(1));
    AtomicReference<String> lateCorrelation = new AtomicReference<>();
    server.setLateResultHandler((key, correlation, resp) -> lateCorrelation.set(correlation));
    WebSocketSession session = openSession(server, "agent-1");
    CompletableFuture<JsonRpcResponse> f1 =
        server.invoke("agent-1", "x.y", null, Duration.ofMillis(50), "op-1");
    CompletableFuture<JsonRpcResponse> f2 =
        server.invoke("agent-1", "x.y", null, Duration.ofMillis(50), "op-2");
    assertFailsWithCode(f1, IjsonrpcErrorCode.INVOKE_TIMEOUT);
    assertFailsWithCode(f2, IjsonrpcErrorCode.INVOKE_TIMEOUT);

    pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"result\":\"late\",\"id\":1}");
    assertThat(lateCorrelation.get()).as("宽限内迟到响应仍携带关联号").isEqualTo("op-1");

    Thread.sleep(1_500);
    pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"result\":\"late\",\"id\":2}");
    assertThat(lateCorrelation.get()).as("过期摘除后迟到响应不可关联").isNull();
  }

  @Test
  void correlationRegistryCapRejectsNewCorrelationButInvokeProceeds() throws Exception {
    JsonRpcServer server = newServer();
    AtomicReference<String> lateCorrelation = new AtomicReference<>("<unset>");
    server.setLateResultHandler((key, correlation, resp) -> lateCorrelation.set(correlation));
    WebSocketSession session = openSession(server, "agent-1");
    for (int i = 0; i < JsonRpcServer.MAX_CORRELATIONS - 1; i++) {
      server.invoke("agent-1", "x.y", null, Duration.ofSeconds(300), "op-" + i);
    }

    CompletableFuture<JsonRpcResponse> edge =
        server.invoke("agent-1", "x.y", null, Duration.ofMillis(50), "op-edge");
    assertFailsWithCode(edge, IjsonrpcErrorCode.INVOKE_TIMEOUT);
    pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"result\":\"late\",\"id\":10000}");
    assertThat(lateCorrelation.get()).as("上限内的登记仍有效").isEqualTo("op-edge");
    server.invoke("agent-1", "x.y", null, Duration.ofSeconds(300), "op-refill");

    CompletableFuture<JsonRpcResponse> over =
        server.invoke("agent-1", "x.y", null, Duration.ofMillis(50), "op-over");
    assertFailsWithCode(over, IjsonrpcErrorCode.INVOKE_TIMEOUT);
    pushMessage(server, session, "{\"jsonrpc\":\"2.0\",\"result\":\"late\",\"id\":10002}");
    assertThat(lateCorrelation.get()).as("超限后关联号不再登记，迟到响应不可关联").isNull();
  }
}
