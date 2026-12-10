/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import com.hatchet.v1.shared.condition.ConditionProto;
import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableWaitChannel;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import com.wxcount.hatchet.sdk.HatchetRunEvictedException;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.PojoStructMapper;
import com.wxcount.hatchet.sdk.WaitCondition;
import com.wxcount.hatchet.sdk.WaitResult;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import lombok.extern.slf4j.Slf4j;

@SuppressWarnings({
  "PMD.CouplingBetweenObjects",
  "PMD.GodClass",
  "PMD.AvoidUsingVolatile",
  "PMD.NullAssignment",
  "PMD.ExhaustiveSwitchHasDefault",
  "PMD.UnnecessaryImport"
})
@SuppressFBWarnings("THROWS_METHOD_THROWS_RUNTIMEEXCEPTION")
@Slf4j
public class V1DurableWaitChannel implements DurableWaitChannel {

  private static String refKey(String durableTaskExternalId, int invocationCount) {
    return durableTaskExternalId + ":" + invocationCount;
  }

  private static String deriveWaitKind(List<WaitCondition> conditions) {
    for (WaitCondition condition : conditions) {
      if (condition.type() == WaitCondition.Type.EVENT) {
        return condition.eventKey();
      }
    }
    return "sleep";
  }

  private final V1DispatcherGrpc.V1DispatcherStub stub;
  private final String workerId;

  private final DurableWaitHook hook;

  private volatile StreamObserver<V1DispatcherProto.DurableTaskRequest> requestStream;

  private final AtomicBoolean started = new AtomicBoolean(false);

  private final AtomicBoolean failed = new AtomicBoolean(false);

  private final ReentrantLock sendLock = new ReentrantLock();

  private record PendingWait(
      CompletableFuture<V1DispatcherProto.DurableEventLogEntryRef> ackFuture,
      CompletableFuture<V1DispatcherProto.DurableTaskEventLogEntryCompletedResponse>
          completedFuture) {}

  private final Map<String, PendingWait> pendingWaits = new ConcurrentHashMap<>();

  public V1DurableWaitChannel(V1DispatcherGrpc.V1DispatcherStub stub, String workerId) {
    this(stub, workerId, null);
  }

  public V1DurableWaitChannel(
      V1DispatcherGrpc.V1DispatcherStub stub, String workerId, DurableWaitHook hook) {
    if (stub == null) {
      throw new HatchetArgumentException("stub must not be null");
    }
    if (workerId == null || workerId.isBlank()) {
      throw new HatchetArgumentException("workerId must not be null or blank");
    }
    this.stub = stub;
    this.workerId = workerId;
    this.hook = hook;
  }

  public void start() {
    if (!started.compareAndSet(false, true)) {
      throw new HatchetStateException("V1DurableWaitChannel already started");
    }
    CompletableFuture<Void> handshake = new CompletableFuture<>();
    StreamObserver<V1DispatcherProto.DurableTaskResponse> responseObserver =
        new StreamObserver<>() {
          @Override
          public void onNext(V1DispatcherProto.DurableTaskResponse response) {
            if (response.hasRegisterWorker()) {
              log.info(
                  "v1 register_worker ack received: workerId={}",
                  response.getRegisterWorker().getWorkerId());
              handshake.complete(null);
            } else if (response.hasWaitForAck()) {
              handleWaitForAck(response.getWaitForAck());
            } else if (response.hasEntryCompleted()) {
              handleEntryCompleted(response.getEntryCompleted());
            } else if (response.hasError()) {
              handleError(response.getError());
            } else if (response.hasServerEvict()) {
              handleServerEvict(response.getServerEvict());
            }
          }

          @Override
          public void onError(Throwable t) {
            log.warn("v1 DurableTask stream error", t);
            handshake.completeExceptionally(t);
            failAllPending(t);
          }

          @Override
          public void onCompleted() {
            log.info("v1 DurableTask stream completed by engine");
            failAllPending(new HatchetStateException("v1 stream closed by engine"));
          }
        };
    requestStream = stub.durableTask(responseObserver);

    requestStream.onNext(
        V1DispatcherProto.DurableTaskRequest.newBuilder()
            .setRegisterWorker(
                V1DispatcherProto.DurableTaskRequestRegisterWorker.newBuilder()
                    .setWorkerId(workerId)
                    .build())
            .build());
    try {
      handshake.get(5, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new HatchetStateException("v1 handshake interrupted", e);
    } catch (Exception e) {
      throw new HatchetStateException("v1 handshake failed: " + e.getMessage(), e);
    }
  }

  public void stop() {
    failed.set(true);
    StreamObserver<V1DispatcherProto.DurableTaskRequest> stream = requestStream;
    if (stream != null) {

      sendLock.lock();
      try {
        stream.onCompleted();
      } finally {
        sendLock.unlock();
      }
      requestStream = null;
    }
    failAllPending(new HatchetStateException("v1 stream stopped"));
    started.set(false);
  }

  public WaitResult waitFor(
      String durableTaskExternalId, int invocationCount, List<WaitCondition> conditions) {
    if (durableTaskExternalId == null || durableTaskExternalId.isBlank()) {
      throw new HatchetArgumentException("durableTaskExternalId must not be null or blank");
    }
    if (invocationCount < 1) {
      throw new HatchetArgumentException("invocationCount must be >= 1 but got " + invocationCount);
    }
    if (conditions == null || conditions.isEmpty()) {
      throw new HatchetArgumentException("conditions must not be null or empty");
    }
    if (failed.get()) {
      throw new HatchetStateException("V1DurableWaitChannel already stopped or failed");
    }
    StreamObserver<V1DispatcherProto.DurableTaskRequest> stream = requestStream;
    if (stream == null) {
      throw new HatchetStateException("V1DurableWaitChannel not started");
    }

    String key = refKey(durableTaskExternalId, invocationCount);
    CompletableFuture<V1DispatcherProto.DurableEventLogEntryRef> ackFuture =
        new CompletableFuture<>();
    CompletableFuture<V1DispatcherProto.DurableTaskEventLogEntryCompletedResponse> completedFuture =
        new CompletableFuture<>();
    PendingWait pending = new PendingWait(ackFuture, completedFuture);

    PendingWait existing = pendingWaits.putIfAbsent(key, pending);
    if (existing != null) {
      throw new HatchetStateException(
          "duplicate wait_for for key=" + key + " (previous wait still pending)");
    }

    if (failed.get()) {
      ackFuture.completeExceptionally(
          new HatchetStateException("V1DurableWaitChannel stopped during waitFor for key=" + key));
      completedFuture.completeExceptionally(
          new HatchetStateException("V1DurableWaitChannel stopped during waitFor for key=" + key));
      pendingWaits.remove(key);
      throw new HatchetStateException("V1DurableWaitChannel already stopped or failed");
    }

    V1DispatcherProto.DurableTaskWaitForRequest waitForRequest =
        V1DispatcherProto.DurableTaskWaitForRequest.newBuilder()
            .setDurableTaskExternalId(durableTaskExternalId)
            .setInvocationCount(invocationCount)
            .setWaitForConditions(translateConditions(conditions))
            .build();

    if (failed.get()) {
      ackFuture.completeExceptionally(
          new HatchetStateException("V1DurableWaitChannel stopped during waitFor for key=" + key));
      completedFuture.completeExceptionally(
          new HatchetStateException("V1DurableWaitChannel stopped during waitFor for key=" + key));
      pendingWaits.remove(key);
      throw new HatchetStateException("V1DurableWaitChannel already stopped or failed");
    }

    sendLock.lock();
    try {
      stream.onNext(
          V1DispatcherProto.DurableTaskRequest.newBuilder().setWaitFor(waitForRequest).build());
    } finally {
      sendLock.unlock();
    }

    if (hook != null) {
      DurableWaitHook hk = hook;
      String waitKind = deriveWaitKind(conditions);
      hk.onWaitStart(durableTaskExternalId, invocationCount, waitKind, waitKind);
    }

    try {
      V1DispatcherProto.DurableEventLogEntryRef ref = ackFuture.get(30, TimeUnit.SECONDS);
      if (log.isDebugEnabled()) {
        log.debug("wait_for ack received: ref={}", ref);
      }

      V1DispatcherProto.DurableTaskEventLogEntryCompletedResponse completed =
          completedFuture.get(300, TimeUnit.SECONDS);
      if (log.isDebugEnabled()) {
        log.debug("entry_completed received: ref={}", completed.getRef());
      }

      return translateCompleted(completed, conditions);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw interruptedWaitException(durableTaskExternalId, invocationCount, key, e);
    } catch (java.util.concurrent.ExecutionException e) {
      Throwable cause = e.getCause();
      if (cause instanceof RuntimeException re) {
        throw re;
      }
      throw new HatchetStateException("waitFor failed for key=" + key, cause);
    } catch (java.util.concurrent.TimeoutException e) {
      throw new HatchetStateException("waitFor timeout for key=" + key, e);
    } finally {

      if (hook != null) {
        hook.onWaitEnd(durableTaskExternalId, invocationCount);
      }
      pendingWaits.remove(key);
    }
  }

  private RuntimeException interruptedWaitException(
      String durableTaskExternalId, int invocationCount, String key, InterruptedException cause) {
    if (hook != null && hook.isEvicting(durableTaskExternalId, invocationCount)) {
      return new HatchetRunEvictedException("durable run evicted while waiting: key=" + key, cause);
    }
    return new HatchetStateException("waitFor interrupted for key=" + key, cause);
  }

  @Override
  public WaitResult waitFor(List<WaitCondition> conditions) {
    throw new HatchetStateException(
        "V1DurableWaitChannel.waitFor(List) requires taskId/invocationCount context; "
            + "use waitFor(String, int, List) or ensure DurableContext wiring (Section 7)");
  }

  public void sendEvictInvocation(
      String durableTaskExternalId, int invocationCount, String reason) {
    if (durableTaskExternalId == null || durableTaskExternalId.isBlank()) {
      throw new HatchetArgumentException("durableTaskExternalId must not be null or blank");
    }
    if (invocationCount < 1) {
      throw new HatchetArgumentException("invocationCount must be >= 1 but got " + invocationCount);
    }
    StreamObserver<V1DispatcherProto.DurableTaskRequest> stream = requestStream;
    if (stream == null) {
      throw new HatchetStateException(
          "V1DurableWaitChannel not started (cannot send evict_invocation)");
    }
    if (failed.get()) {
      throw new HatchetStateException(
          "V1DurableWaitChannel already stopped or failed (cannot send evict_invocation)");
    }
    V1DispatcherProto.DurableTaskEvictInvocationRequest.Builder evictBuilder =
        V1DispatcherProto.DurableTaskEvictInvocationRequest.newBuilder()
            .setInvocationCount(invocationCount)
            .setDurableTaskExternalId(durableTaskExternalId);
    if (reason != null && !reason.isBlank()) {
      evictBuilder.setReason(reason);
    }
    try {

      sendLock.lock();
      try {
        stream.onNext(
            V1DispatcherProto.DurableTaskRequest.newBuilder()
                .setEvictInvocation(evictBuilder.build())
                .build());
      } finally {
        sendLock.unlock();
      }
    } catch (RuntimeException e) {

      throw new HatchetRpcException(
          "evict_invocation onNext failed for taskId="
              + durableTaskExternalId
              + " invocationCount="
              + invocationCount,
          e);
    }
  }

  private void handleWaitForAck(V1DispatcherProto.DurableTaskEventWaitForAckResponse ack) {
    V1DispatcherProto.DurableEventLogEntryRef ref = ack.getRef();
    String key = refKey(ref.getDurableTaskExternalId(), ref.getInvocationCount());
    PendingWait pending = pendingWaits.get(key);
    if (pending == null) {
      HatchetStateException ex =
          new HatchetStateException(
              "wait_for_ack for unknown ref: key=" + key + " (protocol violation)");

      failAllPending(ex);
      throw ex;
    }
    pending.ackFuture().complete(ref);
  }

  private void handleEntryCompleted(
      V1DispatcherProto.DurableTaskEventLogEntryCompletedResponse completed) {
    V1DispatcherProto.DurableEventLogEntryRef ref = completed.getRef();
    String key = refKey(ref.getDurableTaskExternalId(), ref.getInvocationCount());
    PendingWait pending = pendingWaits.get(key);
    if (pending == null) {
      HatchetStateException ex =
          new HatchetStateException(
              "entry_completed for unknown ref: key=" + key + " (protocol violation)");

      failAllPending(ex);
      throw ex;
    }
    pending.completedFuture().complete(completed);
  }

  private void handleError(V1DispatcherProto.DurableTaskErrorResponse error) {
    HatchetStateException ex =
        new HatchetStateException(
            "v1 engine error: type="
                + error.getErrorType()
                + " message="
                + error.getErrorMessage());
    if (!error.hasRef()) {

      failAllPending(ex);
      return;
    }
    V1DispatcherProto.DurableEventLogEntryRef ref = error.getRef();
    String key = refKey(ref.getDurableTaskExternalId(), ref.getInvocationCount());
    failPending(key, ex);
  }

  private void handleServerEvict(V1DispatcherProto.DurableTaskServerEvictNotice evict) {
    String taskId = evict.getDurableTaskExternalId();
    int invocationCount = evict.getInvocationCount();
    String key = refKey(taskId, invocationCount);

    failPending(
        key,
        new HatchetRunEvictedException(
            "v1 server evict: taskId=" + taskId + " reason=" + evict.getReason()));

    if (hook != null) {
      hook.onServerEvict(taskId, invocationCount);
    }
  }

  private void failPending(String key, RuntimeException ex) {
    PendingWait pending = pendingWaits.get(key);
    if (pending != null) {
      pending.ackFuture().completeExceptionally(ex);
      pending.completedFuture().completeExceptionally(ex);
    }
  }

  private void failAllPending(Throwable t) {

    failed.set(true);
    for (String key : List.copyOf(pendingWaits.keySet())) {
      PendingWait pending = pendingWaits.remove(key);
      if (pending != null) {
        pending.ackFuture().completeExceptionally(t);
        pending.completedFuture().completeExceptionally(t);
      }
    }
  }

  private static ConditionProto.DurableEventListenerConditions translateConditions(
      List<WaitCondition> conditions) {

    String orGroupId = java.util.UUID.randomUUID().toString();
    ConditionProto.DurableEventListenerConditions.Builder builder =
        ConditionProto.DurableEventListenerConditions.newBuilder();
    for (WaitCondition condition : conditions) {
      switch (condition.type()) {
        case SLEEP -> {
          Duration duration = condition.duration();
          if (duration == null) {
            throw new HatchetStateException(
                "SLEEP WaitCondition missing duration (was it constructed via reflection?)");
          }
          builder.addSleepConditions(
              ConditionProto.SleepMatchCondition.newBuilder()
                  .setBase(
                      ConditionProto.BaseMatchCondition.newBuilder()
                          .setReadableDataKey("sleep")
                          .setAction(ConditionProto.Action.QUEUE)
                          .setOrGroupId(orGroupId)
                          .build())
                  .setSleepFor(toGoDuration(duration))
                  .build());
        }
        case EVENT -> {
          builder.addUserEventConditions(
              ConditionProto.UserEventMatchCondition.newBuilder()
                  .setBase(
                      ConditionProto.BaseMatchCondition.newBuilder()
                          .setReadableDataKey(condition.eventKey())
                          .setAction(ConditionProto.Action.QUEUE)
                          .setOrGroupId(orGroupId)
                          .build())
                  .setUserEventKey(condition.eventKey())
                  .build());
        }
        default ->
            throw new HatchetStateException("unknown WaitCondition type: " + condition.type());
      }
    }
    return builder.build();
  }

  private static String toGoDuration(Duration duration) {
    java.math.BigDecimal seconds =
        java.math.BigDecimal.valueOf(duration.toNanos(), 9).stripTrailingZeros();
    return seconds.toPlainString() + "s";
  }

  private static WaitResult translateCompleted(
      V1DispatcherProto.DurableTaskEventLogEntryCompletedResponse completed,
      List<WaitCondition> conditions) {
    byte[] payloadBytes = completed.getPayload().toByteArray();
    String payload =
        payloadBytes.length == 0
            ? null
            : new String(payloadBytes, java.nio.charset.StandardCharsets.UTF_8);

    List<WaitCondition> eventConditions =
        conditions.stream().filter(c -> c.type() == WaitCondition.Type.EVENT).toList();
    boolean hasSleep = conditions.stream().anyMatch(c -> c.type() == WaitCondition.Type.SLEEP);

    if (payload == null || payload.isBlank()) {
      if (!eventConditions.isEmpty() && !hasSleep) {
        return WaitResult.event(eventConditions.get(0).eventKey(), null);
      }
      if (hasSleep && eventConditions.isEmpty()) {
        return WaitResult.sleep();
      }
      throw new HatchetStateException(
          "entry_completed with empty payload for mixed or-group conditions: " + conditions);
    }

    Map<String, Object> resultsByKey = flattenMatchResultPayload(payload);
    for (WaitCondition eventCondition : eventConditions) {
      Object eventResult = resultsByKey.get(eventCondition.eventKey());
      if (eventResult != null) {
        return WaitResult.event(eventCondition.eventKey(), MAPPER.toJson(eventResult));
      }
    }
    if (hasSleep && resultsByKey.containsKey(SLEEP_READABLE_DATA_KEY)) {
      return WaitResult.sleep();
    }
    throw new HatchetStateException(
        "entry_completed payload has no result for any wait condition (keys="
            + resultsByKey.keySet()
            + ", conditions="
            + conditions
            + ")");
  }

  private static final String SLEEP_READABLE_DATA_KEY = "sleep";

  private static final PojoStructMapper MAPPER = new PojoStructMapper();

  @SuppressWarnings({"unchecked", "PMD.UseConcurrentHashMap"})
  private static Map<String, Object> flattenMatchResultPayload(String payload) {
    Map<String, Object> topLevel = MAPPER.fromJson(payload, Map.class);
    Map<String, Object> flattened = new java.util.LinkedHashMap<>();
    for (Object actionGroup : topLevel.values()) {
      if (!(actionGroup instanceof Map)) {
        continue;
      }
      Map<String, Object> group = (Map<String, Object>) actionGroup;
      for (Map.Entry<String, Object> entry : group.entrySet()) {
        Object value = entry.getValue();
        if (value instanceof List && !((List<?>) value).isEmpty()) {
          flattened.putIfAbsent(entry.getKey(), ((List<?>) value).get(0));
        } else {
          flattened.putIfAbsent(entry.getKey(), value);
        }
      }
    }
    return flattened;
  }
}
