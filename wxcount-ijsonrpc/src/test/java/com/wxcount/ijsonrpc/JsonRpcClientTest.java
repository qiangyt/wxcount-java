/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.json.JacksonHelper;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class JsonRpcClientTest {

  @Test
  void notificationNeverReachesDispatcherNorThrows() throws Exception {

    JsonRpcDispatcher dispatcher = mock(JsonRpcDispatcher.class);
    JsonRpcClient client = new JsonRpcClient(JacksonHelper.DEFAULT, dispatcher, Runnable::run);
    WebSocketSession session = mock(WebSocketSession.class);

    assertThatCode(
            () ->
                client.handleIncoming(
                    session, "{\"jsonrpc\":\"2.0\",\"method\":\"_pong\",\"params\":{\"t\":1}}"))
        .doesNotThrowAnyException();
    assertThatCode(
            () ->
                client.handleIncoming(
                    session, "{\"jsonrpc\":\"2.0\",\"method\":\"unknown.notify\"}"))
        .doesNotThrowAnyException();

    verify(dispatcher, never()).dispatch(any());
    verify(dispatcher, never()).dispatchAsync(any());
    verify(session, never()).sendMessage(any());
  }

  @Test
  void ackNotifyRoutesStringAckId() throws Exception {
    JsonRpcDispatcher dispatcher = new JsonRpcDispatcher();
    JsonRpcClient client = new JsonRpcClient(JacksonHelper.DEFAULT, dispatcher, Runnable::run);
    List<String> acks = new CopyOnWriteArrayList<>();
    client.onAck(acks::add);
    WebSocketSession session = mock(WebSocketSession.class);

    client.handleIncoming(
        session, "{\"jsonrpc\":\"2.0\",\"method\":\"_ack\",\"params\":{\"ackId\":\"op-Xg5z\"}}");

    assertThat(acks).containsExactly("op-Xg5z");
    verify(session, never()).sendMessage(any());
  }

  @Test
  void numericAckIdIsAcceptedAsString() throws Exception {
    JsonRpcDispatcher dispatcher = new JsonRpcDispatcher();
    JsonRpcClient client = new JsonRpcClient(JacksonHelper.DEFAULT, dispatcher, Runnable::run);
    List<String> acks = new CopyOnWriteArrayList<>();
    client.onAck(acks::add);
    WebSocketSession session = mock(WebSocketSession.class);

    client.handleIncoming(
        session, "{\"jsonrpc\":\"2.0\",\"method\":\"_ack\",\"params\":{\"ackId\":42}}");

    assertThat(acks).containsExactly("42");
  }

  @Test
  void nonScalarAckIdIsIgnoredWithoutThrowing() throws Exception {
    JsonRpcDispatcher dispatcher = new JsonRpcDispatcher();
    JsonRpcClient client = new JsonRpcClient(JacksonHelper.DEFAULT, dispatcher, Runnable::run);
    List<String> acks = new CopyOnWriteArrayList<>();
    client.onAck(acks::add);
    WebSocketSession session = mock(WebSocketSession.class);

    assertThatCode(
            () ->
                client.handleIncoming(
                    session,
                    "{\"jsonrpc\":\"2.0\",\"method\":\"_ack\",\"params\":{\"ackId\":true}}"))
        .doesNotThrowAnyException();
    assertThat(acks).isEmpty();
  }

  @Test
  void notifyWhenNotConnectedIsDroppedWithoutThrowing() {
    JsonRpcClient client =
        new JsonRpcClient(JacksonHelper.DEFAULT, new JsonRpcDispatcher(), Runnable::run);

    assertThatCode(() -> client.notify("agent.register", null)).doesNotThrowAnyException();
  }

  @Test
  void responseShapedMessageIsDroppedWithoutReachingDispatcher() throws Exception {

    JsonRpcDispatcher dispatcher = mock(JsonRpcDispatcher.class);
    JsonRpcClient client = new JsonRpcClient(JacksonHelper.DEFAULT, dispatcher, Runnable::run);
    WebSocketSession session = mock(WebSocketSession.class);

    assertThatCode(
            () -> client.handleIncoming(session, "{\"jsonrpc\":\"2.0\",\"result\":\"x\",\"id\":1}"))
        .doesNotThrowAnyException();

    verify(dispatcher, never()).dispatch(any());
    verify(dispatcher, never()).dispatchAsync(any());
    verify(session, never()).sendMessage(any());
  }

  @Test
  void malformedInboundMessageIsWarnedNotThrown() throws Exception {
    JsonRpcClient client =
        new JsonRpcClient(JacksonHelper.DEFAULT, new JsonRpcDispatcher(), Runnable::run);
    WebSocketSession session = mock(WebSocketSession.class);

    String longGarbage = "not-json-".repeat(50);
    assertThatCode(() -> client.handleIncoming(session, longGarbage)).doesNotThrowAnyException();
    verify(session, never()).sendMessage(any());
  }

  @Test
  void responseSendFailureIsWarnedNotThrown() throws Exception {
    JsonRpcDispatcher dispatcher = new JsonRpcDispatcher();
    AtomicInteger handlerCalls = new AtomicInteger();
    dispatcher.register(
        "slot.exec",
        req -> {
          handlerCalls.incrementAndGet();
          return "done";
        });
    JsonRpcClient client = new JsonRpcClient(JacksonHelper.DEFAULT, dispatcher, Runnable::run);
    WebSocketSession session = mock(WebSocketSession.class);
    doThrow(new IOException("connection closed")).when(session).sendMessage(any());

    assertThatCode(
            () ->
                client.handleIncoming(
                    session, "{\"jsonrpc\":\"2.0\",\"method\":\"slot.exec\",\"id\":3}"))
        .doesNotThrowAnyException();
    assertThat(handlerCalls.get()).isOne();
  }

  @Test
  void ackWithoutListenerIsIgnored() {
    JsonRpcClient client =
        new JsonRpcClient(JacksonHelper.DEFAULT, new JsonRpcDispatcher(), Runnable::run);
    WebSocketSession session = mock(WebSocketSession.class);

    assertThatCode(
            () ->
                client.handleIncoming(
                    session, "{\"jsonrpc\":\"2.0\",\"method\":\"_ack\",\"params\":{\"ackId\":7}}"))
        .doesNotThrowAnyException();
  }
}
