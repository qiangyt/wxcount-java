/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import java.util.function.BiConsumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Slf4j
public class JsonRpcServerHandler extends TextWebSocketHandler {

  public static final String ATTR_CONNECTION_KEY = "ijsonrpc.connectionKey";

  private final JsonRpcServer server;

  JsonRpcServerHandler(JsonRpcServer server) {
    this.server = server;
  }

  @Override
  public void afterConnectionEstablished(WebSocketSession session) {
    Object key = session.getAttributes().get(ATTR_CONNECTION_KEY);
    if (key instanceof String connectionKey && !connectionKey.isBlank()) {
      server.registerConnection(connectionKey, session);
    } else {

      log.warn(
          "[ijsonrpc-server] connection established without key, sessionId={}", session.getId());
    }
  }

  @Override
  protected void handleTextMessage(WebSocketSession session, TextMessage message) {
    String payload = message.getPayload();
    try {
      dispatchTextMessage(session, payload);
    } catch (Exception e) {
      log.warn(
          "[ijsonrpc-server] inbound message failed, payload=<{}>, err={}", abbreviate(payload), e);
    }
  }

  private void dispatchTextMessage(WebSocketSession session, String payload) {
    String key = connectionKey(session);
    if (server.codec().isResponse(payload)) {
      JsonRpcResponse response = server.codec().decodeResponse(payload);
      if (!server.completePending(key, session, response)) {
        routeLateResult(key, response);
      }
    } else {
      routeNotify(key, session, server.codec().decodeRequest(payload));
    }
  }

  private static String abbreviate(String payload) {
    return payload.length() <= 200
        ? payload
        : payload.substring(0, 200) + "...(" + payload.length() + " chars)";
  }

  private void routeLateResult(String key, JsonRpcResponse response) {
    BiConsumer<String, JsonRpcResponse> late = server.lateResultHandler();
    if (late == null) {
      log.debug(
          "[ijsonrpc-server] unmatched response dropped (no lateResultHandler), key={}, id={}",
          key,
          response.id());
      return;
    }
    log.debug("[ijsonrpc-server] unmatched response routed, key={}, id={}", key, response.id());
    late.accept(key, response);
  }

  private void routeNotify(String key, WebSocketSession session, JsonRpcRequest request) {
    if (!request.isNotification()) {
      log.warn(
          "[ijsonrpc-server] unexpected call request from client, key={}, method={}",
          key,
          request.method());
      return;
    }
    if ("_ping".equals(request.method())) {
      server.handlePing(key, session);
      return;
    }
    BiConsumer<String, JsonRpcRequest> listener = server.notifyListener();
    if (listener == null) {
      log.warn(
          "[ijsonrpc-server] notify dropped (no listener registered), key={}, method={}",
          key,
          request.method());
      return;
    }
    log.debug("[ijsonrpc-server] notify routed, key={}, method={}", key, request.method());
    listener.accept(key, request);
  }

  @Override
  public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
    Object key = session.getAttributes().get(ATTR_CONNECTION_KEY);
    if (key instanceof String connectionKey && !connectionKey.isBlank()) {
      server.handleDisconnect(connectionKey, session, status);
    } else {
      log.debug("[ijsonrpc-server] closed unregistered connection, sessionId={}", session.getId());
    }
  }

  private String connectionKey(WebSocketSession session) {
    Object key = session.getAttributes().get(ATTR_CONNECTION_KEY);
    if (key instanceof String connectionKey && !connectionKey.isBlank()) {
      return connectionKey;
    }
    throw new JsonRpcException(
        new JsonRpcError(JsonRpcError.INVALID_REQUEST, "no connection key on session", null));
  }
}
