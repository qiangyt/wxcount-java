/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.json.JacksonHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class JsonRpcClientHandlerTest {

  @Test
  void reverseCallRunsOnExecutorAndWritesResponse() throws Exception {
    JsonRpcDispatcher dispatcher = new JsonRpcDispatcher();
    AtomicBoolean handlerRan = new AtomicBoolean();
    dispatcher.register(
        "slot.exec",
        req -> {
          handlerRan.set(true);
          return "done:" + req.method();
        });

    List<Runnable> queued = new ArrayList<>();
    JsonRpcClient client = new JsonRpcClient(JacksonHelper.DEFAULT, dispatcher, Runnable::run);
    JsonRpcClientHandler handler = new JsonRpcClientHandler(client, queued::add);
    WebSocketSession session = mock(WebSocketSession.class);

    handler.handleTextMessage(
        session, new TextMessage("{\"jsonrpc\":\"2.0\",\"method\":\"slot.exec\",\"id\":7}"));

    assertThat(queued).hasSize(1);
    assertThat(handlerRan).isFalse();
    verify(session, never()).sendMessage(any());

    queued.get(0).run();

    assertThat(handlerRan).isTrue();
    ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
    verify(session).sendMessage(sent.capture());
    assertThat(sent.getValue().getPayload())
        .contains("\"result\":\"done:slot.exec\"")
        .contains("\"id\":7");
  }

  @Test
  void controlFrameIsHandledInlineWithoutQueueingIntoExecutor() throws Exception {

    List<Runnable> queued = new ArrayList<>();
    JsonRpcClient client =
        new JsonRpcClient(JacksonHelper.DEFAULT, new JsonRpcDispatcher(), Runnable::run);
    JsonRpcClientHandler handler = new JsonRpcClientHandler(client, queued::add);
    WebSocketSession session = mock(WebSocketSession.class);

    handler.handleTextMessage(
        session, new TextMessage("{\"jsonrpc\":\"2.0\",\"method\":\"_pong\"}"));
    handler.handleTextMessage(
        session,
        new TextMessage(
            "{\"jsonrpc\":\"2.0\",\"method\":\"_ack\",\"params\":{\"ackId\":\"op-1\"}}"));

    assertThat(queued).as("control frames bypass the business executor").isEmpty();
    verify(session, never()).sendMessage(any());
  }
}
