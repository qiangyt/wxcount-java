/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.json.Jackson;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

@Slf4j
public class JsonRpcServer {

  private final JsonRpcCodec codec;
  private final JsonRpcServerHandler handler;
  private final Map<String, JsonRpcConnection> connections = new ConcurrentHashMap<>();

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile BiConsumer<String, JsonRpcRequest> notifyListener;

  @SuppressWarnings("PMD.AvoidUsingVolatile")
  private volatile BiConsumer<String, JsonRpcResponse> lateResultHandler;

  public JsonRpcServer(Jackson jackson) {
    this.codec = new JsonRpcCodec(jackson);
    this.handler = new JsonRpcServerHandler(this);
  }

  JsonRpcCodec codec() {
    return codec;
  }

  BiConsumer<String, JsonRpcRequest> notifyListener() {
    return notifyListener;
  }

  BiConsumer<String, JsonRpcResponse> lateResultHandler() {
    return lateResultHandler;
  }

  public JsonRpcServerHandler handler() {
    return handler;
  }

  public void onNotify(BiConsumer<String, JsonRpcRequest> listener) {
    this.notifyListener = listener;
  }

  public void setLateResultHandler(BiConsumer<String, JsonRpcResponse> handler) {
    this.lateResultHandler = handler;
  }

  public void registerConnection(String connectionKey, WebSocketSession session) {
    session.getAttributes().put(JsonRpcServerHandler.ATTR_CONNECTION_KEY, connectionKey);
    JsonRpcConnection superseded =
        connections.put(connectionKey, new JsonRpcConnection(session, codec));
    if (superseded != null) {
      superseded
          .pending()
          .failAll(new JsonRpcException(IjsonrpcErrorCode.CONNECTION_FAILED, "superseded"));
      log.warn("[ijsonrpc-server] superseded old connection, key={}", connectionKey);
    }
    log.info("[ijsonrpc-server] connection registered, key={}", connectionKey);
  }

  boolean completePending(String key, WebSocketSession session, JsonRpcResponse response) {
    JsonRpcConnection conn = connections.get(key);
    return conn != null && conn.ownsSession(session) && conn.pending().complete(response);
  }

  void handleDisconnect(String key, WebSocketSession session, CloseStatus status) {
    JsonRpcConnection conn = connections.get(key);
    if (conn == null) {
      log.debug("[ijsonrpc-server] close of unknown connection, key={}", key);
      return;
    }
    if (!conn.ownsSession(session)) {
      log.debug(
          "[ijsonrpc-server] close of superseded connection ignored, key={}, sessionId={}",
          key,
          session.getId());
      return;
    }
    connections.remove(key, conn);
    conn.pending()
        .failAll(new JsonRpcException(IjsonrpcErrorCode.CONNECTION_FAILED, "disconnected"));
    log.info("[ijsonrpc-server] connection closed, key={}, status={}", key, status);
  }

  public CompletableFuture<JsonRpcResponse> invoke(
      String connectionKey, String method, Object params, Duration timeout) {
    JsonRpcConnection conn = connections.get(connectionKey);
    if (conn == null) {
      CompletableFuture<JsonRpcResponse> failed = new CompletableFuture<>();
      failed.completeExceptionally(
          new JsonRpcException(
              IjsonrpcErrorCode.CONNECTION_FAILED, "no connection: " + connectionKey));
      return failed;
    }
    long id = conn.nextId();
    CompletableFuture<JsonRpcResponse> future = conn.pending().register(id);

    CompletableFuture.delayedExecutor(timeout.toMillis(), TimeUnit.MILLISECONDS)
        .execute(
            () -> {
              boolean failed =
                  conn.pending()
                      .fail(
                          id,
                          new JsonRpcException(
                              IjsonrpcErrorCode.INVOKE_TIMEOUT, "invoke timeout: " + method));
              if (failed) {
                log.warn(
                    "[ijsonrpc-server] invoke timeout, key={}, method={}, id={}",
                    connectionKey,
                    method,
                    id);
              }
            });
    try {
      conn.sendCall(method, params, id);
      log.debug(
          "[ijsonrpc-server] invoke sent, key={}, method={}, id={}", connectionKey, method, id);
    } catch (Exception e) {
      conn.pending()
          .fail(id, new JsonRpcException(IjsonrpcErrorCode.CONNECTION_FAILED, "send failed", e));
      log.warn(
          "[ijsonrpc-server] invoke send failed, key={}, method={}, id={}",
          connectionKey,
          method,
          id,
          e);
    }
    return future;
  }
}
