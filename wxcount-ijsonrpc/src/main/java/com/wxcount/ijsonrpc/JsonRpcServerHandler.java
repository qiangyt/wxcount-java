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

    String method = "?";
    try {
      String key = connectionKey(session);
      if (server.codec().isResponse(payload)) {
        server.handleResponse(key, session, server.codec().decodeResponse(payload));
      } else {
        JsonRpcRequest request = server.codec().decodeRequest(payload);
        method = request.method();
        routeNotify(key, session, request);
      }
    } catch (Exception e) {

      log.warn(
          "[ijsonrpc-server] inbound message failed, method={}, length={}, err={}",
          method,
          payload.length(),
          summarize(e));
    }
  }

  static String summarize(Exception e) {
    String message = e.getMessage();
    if (message == null || message.isBlank()) {
      return e.getClass().getSimpleName();
    }
    return message.length() <= 200
        ? message
        : message.substring(0, 200) + "...(" + message.length() + " chars)";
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
    if (!server.ownsConnection(key, session)) {
      if (log.isDebugEnabled()) {
        log.debug(
            "[ijsonrpc-server] notify of superseded/unknown connection dropped, key={}, method={}",
            key,
            request.method());
      }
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
    if (log.isDebugEnabled()) {
      log.debug("[ijsonrpc-server] notify routed, key={}, method={}", key, request.method());
    }
    listener.accept(key, request);
  }

  @Override
  public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
    Object key = session.getAttributes().get(ATTR_CONNECTION_KEY);
    if (key instanceof String connectionKey && !connectionKey.isBlank()) {
      server.handleDisconnect(connectionKey, session, status);
    } else {
      if (log.isDebugEnabled()) {
        log.debug(
            "[ijsonrpc-server] closed unregistered connection, sessionId={}", session.getId());
      }
    }
  }

  @Override
  public void handleTransportError(WebSocketSession session, Throwable exception) {
    Object key = session.getAttributes().get(ATTR_CONNECTION_KEY);
    if (key instanceof String connectionKey && !connectionKey.isBlank()) {
      log.warn(
          "[ijsonrpc-server] transport error, key={}, sessionId={}, err={}",
          connectionKey,
          session.getId(),
          exception);
      server.handleDisconnect(connectionKey, session, CloseStatus.SERVER_ERROR);
    } else {
      if (log.isDebugEnabled()) {
        log.debug(
            "[ijsonrpc-server] transport error on unregistered connection, sessionId={}",
            session.getId());
      }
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
