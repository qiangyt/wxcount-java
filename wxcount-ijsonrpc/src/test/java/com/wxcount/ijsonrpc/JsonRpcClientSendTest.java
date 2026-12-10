/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import com.wxcount.common.json.JacksonHelper;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JsonRpcClientSendTest {

  private static final URI URI_ENDPOINT = URI.create("ws://localhost:9090/rpc");
  private static final String AUTH = "Bearer test-token";
  private static final Pattern ID_FIELD = Pattern.compile("\"id\":(\\d+)");

  @Test
  void concurrentSendsFromAllWritersAreSerialized() throws Exception {
    ScriptedWebSocketClient wsClient = new ScriptedWebSocketClient();
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.isOpen()).thenReturn(true);
    when(session.getId()).thenReturn("sess-1");
    wsClient.enqueue(CompletableFuture.completedFuture(session));

    AtomicBoolean sending = new AtomicBoolean(false);
    List<String> lostPayloads = new CopyOnWriteArrayList<>();
    doAnswer(
            inv -> {
              if (!sending.compareAndSet(false, true)) {
                lostPayloads.add(((TextMessage) inv.getArgument(0)).getPayload());
                throw new IllegalStateException("TEXT message pending");
              }
              try {
                Thread.sleep(5);
                return null;
              } finally {
                sending.set(false);
              }
            })
        .when(session)
        .sendMessage(any(TextMessage.class));

    JsonRpcDispatcher dispatcher = new JsonRpcDispatcher();
    dispatcher.register("echo", req -> "ok");
    JsonRpcClient client =
        new JsonRpcClient(
            JacksonHelper.DEFAULT,
            dispatcher,
            Runnable::run,
            new ReconnectPolicy(60_000, 60_000),
            new PingPolicy(20, 60_000),
            wsClient,
            10_000);
    client.connect(URI_ENDPOINT, AUTH);
    wsClient.awaitExecute(1);

    int notifyThreads = 4;
    int notifyPerThread = 20;
    int callThreads = 4;
    int callsPerThread = 20;
    int totalExpected = (notifyThreads * notifyPerThread) + (callThreads * callsPerThread);
    AtomicInteger callIds = new AtomicInteger();
    ExecutorService pool = Executors.newFixedThreadPool(notifyThreads + callThreads);
    CountDownLatch start = new CountDownLatch(1);
    try {
      List<Future<?>> workers = new ArrayList<>();
      for (int i = 0; i < notifyThreads; i++) {
        workers.add(
            pool.submit(
                () -> {
                  start.await();
                  for (int k = 0; k < notifyPerThread; k++) {
                    client.notify("host.beat", null);
                  }
                  return null;
                }));
      }
      for (int i = 0; i < callThreads; i++) {
        workers.add(
            pool.submit(
                () -> {
                  start.await();
                  for (int k = 0; k < callsPerThread; k++) {
                    client.handleIncoming(
                        session,
                        "{\"jsonrpc\":\"2.0\",\"method\":\"echo\",\"id\":"
                            + callIds.incrementAndGet()
                            + "}");
                  }
                  return null;
                }));
      }
      start.countDown();
      for (Future<?> worker : workers) {
        worker.get(10, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }

    assertThat(lostPayloads).isEmpty();

    ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
    verify(session, atLeast(totalExpected)).sendMessage(sent.capture());
    List<String> payloads = sent.getAllValues().stream().map(TextMessage::getPayload).toList();
    assertThat(payloads.stream().filter(p -> p.contains("\"method\":\"host.beat\"")))
        .hasSize(notifyThreads * notifyPerThread);
    assertThat(payloads.stream().filter(p -> p.contains("\"method\":\"_ping\"")).count())
        .isGreaterThanOrEqualTo(1);
    List<String> responses = payloads.stream().filter(p -> p.contains("\"result\"")).toList();
    assertThat(responses).hasSize(callThreads * callsPerThread);
    List<Long> responseIds = new ArrayList<>();
    for (String payload : responses) {
      Matcher m = ID_FIELD.matcher(payload);
      assertThat(m.find()).as("response payload carries id: %s", payload).isTrue();
      responseIds.add(Long.parseLong(m.group(1)));
    }

    assertThat(responseIds)
        .containsExactlyInAnyOrderElementsOf(
            LongStream.rangeClosed(1, callThreads * callsPerThread).boxed().toList());
    client.shutdown();
  }
}
