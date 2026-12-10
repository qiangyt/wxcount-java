/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.embedding;

import com.wxcount.common.exception.BadGatewayException;
import com.wxcount.common.exception.BadRequestException;
import com.wxcount.framework.infra.InfraErrorCode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SpringAiEmbeddingClientTest {

  private static final class RecordingRateGate implements RateGate {
    private final List<Integer> acquiredTokens = new CopyOnWriteArrayList<>();

    @Override
    public void acquire(int estimatedTokens) {
      acquiredTokens.add(estimatedTokens);
    }

    List<Integer> acquiredTokens() {
      return acquiredTokens;
    }
  }

  private SpringAiEmbeddingClient newClient(
      EmbeddingModel model,
      RateGate gate,
      int tokensPerText,
      int maxTokensPerBatch,
      int maxConcurrentBatches) {
    EmbeddingClientProperties properties = new EmbeddingClientProperties();
    properties.setMaxTokensPerBatch(maxTokensPerBatch);
    properties.setMaxConcurrentBatches(maxConcurrentBatches);
    return new SpringAiEmbeddingClient(model, gate, text -> tokensPerText, properties);
  }

  @Test
  @DisplayName(
      "embedAll: batches automatically when exceeding the batch token limit, results merged in original order")
  void embedAllBatchesAndPreservesOrder() {

    EmbeddingModel model = mock(EmbeddingModel.class);
    when(model.embed(anyList()))
        .thenAnswer(
            inv -> {
              List<String> batch = inv.getArgument(0);
              return batch.stream().map(t -> new float[] {t.length()}).toList();
            });
    SpringAiEmbeddingClient client = newClient(model, new RecordingRateGate(), 4000, 8000, 4);

    List<float[]> vectors = client.embedAll(List.of("a", "bb", "ccc"));

    assertEquals(3, vectors.size());

    assertArrayEquals(new float[] {1}, vectors.get(0));
    assertArrayEquals(new float[] {2}, vectors.get(1));
    assertArrayEquals(new float[] {3}, vectors.get(2));

    ArgumentCaptor<List<String>> captor = ArgumentCaptor.captor();
    verify(model, times(2)).embed(captor.capture());
    List<List<String>> captured = captor.getAllValues();
    assertTrue(captured.contains(List.of("a", "bb")));
    assertTrue(captured.contains(List.of("ccc")));
  }

  @Test
  @DisplayName("embedAll: empty list returns empty without calling the underlying model")
  void embedAllEmpty() {
    EmbeddingModel model = mock(EmbeddingModel.class);
    SpringAiEmbeddingClient client = newClient(model, new RecordingRateGate(), 100, 8000, 4);

    List<float[]> vectors = client.embedAll(List.of());

    assertTrue(vectors.isEmpty());
    verifyNoInteractions(model);
  }

  @Test
  @DisplayName(
      "single chunk exceeding maxTokensPerBatch → INFRA-4005 fail-fast (no truncation, no underlying call)")
  void oversizedChunkFails() {
    EmbeddingModel model = mock(EmbeddingModel.class);
    SpringAiEmbeddingClient client = newClient(model, new RecordingRateGate(), 9999, 8000, 4);

    BadRequestException e =
        assertThrows(BadRequestException.class, () -> client.embedAll(List.of("too long")));

    assertEquals("INFRA-4005", e.getErrorCode().code());
    verifyNoInteractions(model);
  }

  @Test
  @DisplayName(
      "RateGate is acquired before each batch, permits include the batch's estimated token count")
  void rateGateAcquiredPerBatch() {

    EmbeddingModel model = mock(EmbeddingModel.class);
    when(model.embed(anyList()))
        .thenAnswer(
            inv -> {
              List<String> batch = inv.getArgument(0);
              return batch.stream().map(t -> new float[] {1}).toList();
            });
    RecordingRateGate gate = new RecordingRateGate();
    SpringAiEmbeddingClient client = newClient(model, gate, 4000, 8000, 4);

    client.embedAll(List.of("a", "bb", "ccc"));

    assertEquals(2, gate.acquiredTokens().size());
    assertTrue(gate.acquiredTokens().contains(8000));
    assertTrue(gate.acquiredTokens().contains(4000));
  }

  @Test
  @DisplayName(
      "persistent underlying failure → wrapped as BadGatewayException(INFRA-5004), cause preserved")
  void persistentFailureWrapped() {
    EmbeddingModel model = mock(EmbeddingModel.class);
    RuntimeException upstream = new RuntimeException("upstream down");
    when(model.embed(anyList())).thenThrow(upstream);
    SpringAiEmbeddingClient client = newClient(model, new RecordingRateGate(), 10, 8000, 4);

    BadGatewayException e =
        assertThrows(BadGatewayException.class, () -> client.embedAll(List.of("x")));

    assertEquals("INFRA-5004", e.getErrorCode().code());
    assertEquals(upstream, e.getCause());
  }

  @Test
  @DisplayName("embed single passes through to the underlying EmbeddingModel")
  void embedSingle() {
    EmbeddingModel model = mock(EmbeddingModel.class);
    float[] expected = new float[] {0.1f, 0.2f, 0.3f};
    when(model.embed("Hello")).thenReturn(expected);
    SpringAiEmbeddingClient client = newClient(model, new RecordingRateGate(), 10, 8000, 4);

    float[] vector = client.embed("Hello");

    assertArrayEquals(expected, vector);
    verify(model, times(1)).embed("Hello");
  }

  @Test
  @DisplayName(
      "embed single exceeding the token cap fails fast with INFRA-4005 (same rule as embedAll)")
  void embedSingleTooLargeFailsFast() {
    EmbeddingModel model = mock(EmbeddingModel.class);

    SpringAiEmbeddingClient client = newClient(model, new RecordingRateGate(), 9000, 8000, 4);

    BadRequestException e = assertThrows(BadRequestException.class, () -> client.embed("x"));

    assertEquals("INFRA-4005", e.getErrorCode().code());

    verifyNoInteractions(model);
  }

  @Test
  @DisplayName(
      "virtual thread interrupted (InterruptedException propagated via Future) → awaitAll restores the calling thread's interrupt flag")
  void interruptFlagRestoredWhenBatchInterrupted() {

    EmbeddingModel model = mock(EmbeddingModel.class);
    RateGate interruptingGate =
        ignored -> {
          Thread.currentThread().interrupt();

          throwInterruptedFromCurrentThread();
        };
    SpringAiEmbeddingClient client = newClient(model, interruptingGate, 10, 8000, 4);

    try {
      assertThrows(BadGatewayException.class, () -> client.embedAll(List.of("x")));

      assertTrue(
          Thread.currentThread().isInterrupted(),
          "calling thread interrupt flag should be restored");
    } finally {

      Thread.interrupted();
    }
  }

  private static void throwInterruptedFromCurrentThread() {
    try {
      new java.util.concurrent.Semaphore(0).acquire();
    } catch (InterruptedException e) {

      SpringAiEmbeddingClientTest.<RuntimeException>sneakyThrow(e);
    }
  }

  @SuppressWarnings("unchecked")
  private static <T extends Throwable> void sneakyThrow(Throwable t) throws T {
    throw (T) t;
  }

  @Test
  @DisplayName(
      "concurrency: when batch count > maxConcurrentBatches, in-flight underlying calls stay ≤ maxConcurrentBatches")
  void concurrentBatchesBounded() throws Exception {

    EmbeddingModel model = mock(EmbeddingModel.class);
    AtomicInteger inFlight = new AtomicInteger();
    AtomicInteger maxInFlight = new AtomicInteger();
    CountDownLatch entered = new CountDownLatch(2);
    when(model.embed(anyList()))
        .thenAnswer(
            inv -> {
              int now = inFlight.incrementAndGet();
              maxInFlight.accumulateAndGet(now, Math::max);
              entered.countDown();

              assertTrue(entered.await(5, TimeUnit.SECONDS));
              inFlight.decrementAndGet();
              List<String> batch = inv.getArgument(0);
              return batch.stream().map(t -> new float[] {1}).toList();
            });
    List<String> texts = new ArrayList<>(Collections.nCopies(8, "w"));
    SpringAiEmbeddingClient client = newClient(model, new RecordingRateGate(), 4000, 4000, 2);

    List<float[]> vectors = client.embedAll(texts);

    assertEquals(8, vectors.size());

    org.mockito.ArgumentCaptor<List<String>> batchCaptor =
        org.mockito.ArgumentCaptor.forClass(List.class);
    verify(model, times(8)).embed(batchCaptor.capture());
    List<String> batchedTexts = batchCaptor.getAllValues().stream().flatMap(List::stream).toList();
    assertEquals(texts, batchedTexts);

    assertTrue(maxInFlight.get() <= 2, "maxInFlight=" + maxInFlight.get());
  }

  @Test
  @DisplayName("production constructor: JTokkit CL100K estimator wired and used for batching")
  void productionConstructor_usesJTokkitEstimator() {
    EmbeddingModel model = mock(EmbeddingModel.class);
    when(model.embed(anyList()))
        .thenAnswer(
            inv -> {
              List<String> batch = inv.getArgument(0);
              return batch.stream().map(t -> new float[] {1}).toList();
            });
    RecordingRateGate gate = new RecordingRateGate();
    EmbeddingClientProperties properties = new EmbeddingClientProperties();
    properties.setMaxTokensPerBatch(8000);
    properties.setMaxConcurrentBatches(4);

    SpringAiEmbeddingClient client = new SpringAiEmbeddingClient(model, gate, properties);

    List<float[]> vectors = client.embedAll(List.of("hello world", "embedding test"));

    assertEquals(2, vectors.size());

    assertFalse(gate.acquiredTokens().isEmpty());
    gate.acquiredTokens().forEach(tokens -> assertTrue(tokens > 0, "jtokkit estimate > 0"));
  }

  @Test
  @DisplayName(
      "getModelName: OpenAi model with options returns model name; null options returns null")
  void getModelName_openAiModelVariants() {
    EmbeddingModel namedModel = mock(OpenAiEmbeddingModel.class);
    when(((OpenAiEmbeddingModel) namedModel).getOptions())
        .thenReturn(OpenAiEmbeddingOptions.builder().model("text-embedding-3-small").build());
    SpringAiEmbeddingClient named = newClient(namedModel, new RecordingRateGate(), 10, 8000, 4);
    assertEquals("text-embedding-3-small", named.getModelName());

    EmbeddingModel unnamedModel = mock(OpenAiEmbeddingModel.class);
    when(((OpenAiEmbeddingModel) unnamedModel).getOptions()).thenReturn(null);
    SpringAiEmbeddingClient unnamed = newClient(unnamedModel, new RecordingRateGate(), 10, 8000, 4);
    assertNull(unnamed.getModelName());

    EmbeddingModel otherModel = mock(EmbeddingModel.class);
    SpringAiEmbeddingClient other = newClient(otherModel, new RecordingRateGate(), 10, 8000, 4);
    assertNull(other.getModelName());
  }

  @Test
  @DisplayName(
      "awaitAll: pending interrupt at get() entry -> BadGatewayException(INFRA-5004) and flag restored")
  void directInterruptedException_mapsToBadGatewayAndRestoresFlag() {
    EmbeddingModel model = mock(EmbeddingModel.class);
    when(model.embed(anyList()))
        .thenAnswer(
            inv -> {
              List<String> batch = inv.getArgument(0);
              return batch.stream().map(t -> new float[] {1}).toList();
            });
    SpringAiEmbeddingClient client = newClient(model, new RecordingRateGate(), 10, 8000, 4);

    Thread.currentThread().interrupt();
    try {
      BadGatewayException e =
          assertThrows(BadGatewayException.class, () -> client.embedAll(List.of("x")));
      assertEquals("INFRA-5004", e.getErrorCode().code());
      assertTrue(
          Thread.currentThread().isInterrupted(), "awaitAll must restore the interrupt flag");
    } finally {
      Thread.interrupted();
    }
  }

  @Test
  @DisplayName(
      "awaitAll: interrupt while blocked in get() -> BadGatewayException(INFRA-5004) and flag restored")
  void runningInterrupt_mapsToBadGatewayAndRestoresFlag() throws Exception {
    CountDownLatch embedStarted = new CountDownLatch(1);
    CountDownLatch releaseEmbed = new CountDownLatch(1);
    EmbeddingModel model = mock(EmbeddingModel.class);
    when(model.embed(anyList()))
        .thenAnswer(
            inv -> {
              embedStarted.countDown();
              assertTrue(releaseEmbed.await(10, TimeUnit.SECONDS), "embed latch released");
              return List.of(new float[] {1});
            });
    SpringAiEmbeddingClient client = newClient(model, new RecordingRateGate(), 10, 8000, 4);

    Thread testThread = Thread.currentThread();
    Thread interrupter =
        new Thread(
            () -> {
              try {
                assertTrue(embedStarted.await(10, TimeUnit.SECONDS), "embed started");
                Thread.sleep(100);
                testThread.interrupt();
              } catch (InterruptedException e) {
                throw new RuntimeException(e);
              }
            });
    interrupter.start();
    try {
      BadGatewayException e =
          assertThrows(BadGatewayException.class, () -> client.embedAll(List.of("x")));
      assertEquals("INFRA-5004", e.getErrorCode().code());
      assertTrue(
          Thread.currentThread().isInterrupted(), "awaitAll must restore the interrupt flag");
    } finally {
      Thread.interrupted();
      releaseEmbed.countDown();
      interrupter.join();
    }
  }

  @Test
  @DisplayName(
      "embed failure mapping: BadRequestException/BadGatewayException pass through unwrapped")
  void embedErrorMapping_passthroughOfMappedExceptions() {
    BadRequestException badRequest =
        new BadRequestException(InfraErrorCode.EMBEDDING_CHUNK_TOO_LARGE, new Object[] {"x"});
    EmbeddingModel brModel = mock(EmbeddingModel.class);
    when(brModel.embed(anyList())).thenThrow(badRequest);
    SpringAiEmbeddingClient brClient = newClient(brModel, new RecordingRateGate(), 10, 8000, 4);
    assertSame(
        badRequest, assertThrows(BadRequestException.class, () -> brClient.embedAll(List.of("x"))));

    BadGatewayException badGateway =
        new BadGatewayException(InfraErrorCode.EMBEDDING_FAILED, "litellm 502");
    EmbeddingModel bgModel = mock(EmbeddingModel.class);
    when(bgModel.embed(anyList())).thenThrow(badGateway);
    SpringAiEmbeddingClient bgClient = newClient(bgModel, new RecordingRateGate(), 10, 8000, 4);
    assertSame(
        badGateway, assertThrows(BadGatewayException.class, () -> bgClient.embedAll(List.of("x"))));
  }

  @Test
  @DisplayName("embed failure mapping: result size mismatch -> fail-fast BadGatewayException")
  void embedErrorMapping_sizeMismatchFailsFast() {
    EmbeddingModel model = mock(EmbeddingModel.class);

    when(model.embed(anyList())).thenReturn(List.of(new float[] {1}));
    SpringAiEmbeddingClient client = newClient(model, new RecordingRateGate(), 10, 8000, 4);

    BadGatewayException e =
        assertThrows(BadGatewayException.class, () -> client.embedAll(List.of("a", "b")));

    assertEquals("INFRA-5004", e.getErrorCode().code());
    assertTrue(e.getMessage().contains("size mismatch"));
  }
}
