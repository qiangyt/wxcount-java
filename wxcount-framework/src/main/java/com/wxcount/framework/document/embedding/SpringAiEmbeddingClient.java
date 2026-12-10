/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.embedding;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import com.wxcount.common.exception.BadGatewayException;
import com.wxcount.common.exception.BadRequestException;
import com.wxcount.framework.infra.InfraErrorCode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.function.ToIntFunction;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;

public class SpringAiEmbeddingClient implements EmbeddingClient {

  private static final Encoding ENCODING =
      Encodings.newLazyEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);

  private final EmbeddingModel embeddingModel;
  private final RateGate rateGate;
  private final ToIntFunction<String> tokenEstimator;
  private final EmbeddingClientProperties properties;

  public SpringAiEmbeddingClient(
      EmbeddingModel embeddingModel, RateGate rateGate, EmbeddingClientProperties properties) {
    this(embeddingModel, rateGate, ENCODING::countTokens, properties);
  }

  public SpringAiEmbeddingClient(
      EmbeddingModel embeddingModel,
      RateGate rateGate,
      ToIntFunction<String> tokenEstimator,
      EmbeddingClientProperties properties) {
    this.embeddingModel = embeddingModel;
    this.rateGate = rateGate;
    this.tokenEstimator = tokenEstimator;
    this.properties = properties;
  }

  @Override
  public float[] embed(String text) {

    estimateAndPrecheck(List.of(text));
    return embeddingModel.embed(text);
  }

  @Override
  public List<float[]> embedAll(List<String> texts) {
    if (texts.isEmpty()) {
      return List.of();
    }
    int[] estimates = estimateAndPrecheck(texts);
    List<List<Integer>> batches = partitionByTokens(estimates);
    return executeBatches(texts, estimates, batches);
  }

  @Override
  public String getModelName() {
    if (embeddingModel instanceof OpenAiEmbeddingModel openAiEmbeddingModel) {
      OpenAiEmbeddingOptions options = openAiEmbeddingModel.getOptions();
      return options != null ? options.getModel() : null;
    }
    return null;
  }

  private int[] estimateAndPrecheck(List<String> texts) {
    int maxTokensPerBatch = properties.getMaxTokensPerBatch();
    int[] estimates = new int[texts.size()];
    for (int i = 0; i < texts.size(); i++) {
      estimates[i] = tokenEstimator.applyAsInt(texts.get(i));
      if (estimates[i] > maxTokensPerBatch) {
        throw new BadRequestException(
            InfraErrorCode.EMBEDDING_CHUNK_TOO_LARGE,
            new Object[] {"index=" + i + ", tokens=" + estimates[i]});
      }
    }
    return estimates;
  }

  private List<List<Integer>> partitionByTokens(int[] estimates) {
    int maxTokensPerBatch = properties.getMaxTokensPerBatch();
    List<List<Integer>> batches = new ArrayList<>();
    List<Integer> current = new ArrayList<>();
    int currentTokens = 0;
    for (int i = 0; i < estimates.length; i++) {

      if (!current.isEmpty() && currentTokens + estimates[i] > maxTokensPerBatch) {
        batches.add(current);
        current = new ArrayList<>();
        currentTokens = 0;
      }
      current.add(i);
      currentTokens += estimates[i];
    }
    if (!current.isEmpty()) {
      batches.add(current);
    }
    return batches;
  }

  @SuppressWarnings("PMD.DoNotUseThreads")
  private List<float[]> executeBatches(
      List<String> texts, int[] estimates, List<List<Integer>> batches) {

    if (Thread.currentThread().isInterrupted()) {
      throw new BadGatewayException(
          InfraErrorCode.EMBEDDING_FAILED,
          "interrupted while awaiting embedding batches",
          new InterruptedException());
    }
    Semaphore semaphore = new Semaphore(properties.getMaxConcurrentBatches());
    List<float[]> merged = new ArrayList<>(Collections.nCopies(texts.size(), null));
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      List<Future<?>> futures = new ArrayList<>();
      int offset = 0;
      for (List<Integer> batch : batches) {
        final int start = offset;
        List<String> batchTexts = batch.stream().map(texts::get).toList();
        int batchTokens = batch.stream().mapToInt(i -> estimates[i]).sum();
        futures.add(
            executor.submit(
                () -> {
                  semaphore.acquire();
                  try {
                    rateGate.acquire(batchTokens);
                    List<float[]> vectors = embedWithErrorMapping(batchTexts);
                    for (int j = 0; j < vectors.size(); j++) {
                      merged.set(start + j, vectors.get(j));
                    }
                  } finally {
                    semaphore.release();
                  }
                  return null;
                }));
        offset += batch.size();
      }
      awaitAll(futures);
    }
    return merged;
  }

  @SuppressWarnings({"PMD.DoNotUseThreads", "PMD.PreserveStackTrace"})

  private void awaitAll(List<Future<?>> futures) {
    for (Future<?> future : futures) {
      try {
        future.get();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new BadGatewayException(
            InfraErrorCode.EMBEDDING_FAILED, "interrupted while awaiting embedding batches", e);
      } catch (ExecutionException e) {
        Throwable cause = e.getCause();

        if (cause instanceof InterruptedException) {
          Thread.currentThread().interrupt();
        }
        if (cause instanceof RuntimeException runtimeException) {
          throw runtimeException;
        }
        throw new BadGatewayException(
            InfraErrorCode.EMBEDDING_FAILED, String.valueOf(cause), cause);
      }
    }
  }

  @SuppressWarnings(
      "PMD.AvoidCatchingGenericException")
  private List<float[]> embedWithErrorMapping(List<String> batch) {
    final List<float[]> vectors;
    try {
      vectors = embeddingModel.embed(batch);
    } catch (BadRequestException | BadGatewayException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new BadGatewayException(
          InfraErrorCode.EMBEDDING_FAILED, String.valueOf(e.getMessage()), e);
    }

    if (vectors.size() != batch.size()) {
      throw new BadGatewayException(
          InfraErrorCode.EMBEDDING_FAILED,
          "embedding result size mismatch: expected="
              + batch.size()
              + ", actual="
              + vectors.size());
    }
    return vectors;
  }
}
