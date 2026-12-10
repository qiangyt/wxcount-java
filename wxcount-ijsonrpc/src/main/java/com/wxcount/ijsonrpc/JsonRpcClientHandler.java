/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import java.util.concurrent.Executor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

public class JsonRpcClientHandler extends TextWebSocketHandler {

  private final JsonRpcClient client;
  private final Executor executor;

  JsonRpcClientHandler(JsonRpcClient client, Executor executor) {
    this.client = client;
    this.executor = executor;
  }

  @Override
  protected void handleTextMessage(WebSocketSession session, TextMessage message) {
    executor.execute(() -> client.handleIncoming(session, message.getPayload()));
  }

  @Override
  public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
    client.handleConnectionClosed(session, status);
  }

  @Override
  public void handleTransportError(WebSocketSession session, Throwable exception) {
    client.handleTransportError(session, exception);
  }
}
