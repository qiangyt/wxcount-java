/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.WaitCondition;
import io.grpc.ManagedChannel;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.NettyServerBuilder;
import io.grpc.stub.StreamObserver;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class V1DurableWaitChannelNettyConcurrencyTest {

  private static final int CONCURRENCY = 300;

  private static final int ROUNDS = 5;

  private static final int ROUND_ENQUEUE_TIMEOUT_SECONDS = 10;

  private static final int ROUND_DRAIN_TIMEOUT_SECONDS = 15;

  private static final long FAKE_SERVER_PROCESS_DELAY_MS = 2;

  private static final int HANDSHAKE_TIMEOUT_SECONDS = 5;

  @Test
  void waitFor_concurrentSendOnRealNetty_shouldNotHitMessageFramerRace() throws Exception {
    long testStart = System.currentTimeMillis();
    List<String> framerRaceErrors = new ArrayList<>();

    for (int round = 0; round < ROUNDS; round++) {
      final int r = round;

      NoAckFakeV1Dispatcher fakeServer = new NoAckFakeV1Dispatcher();
      io.grpc.Server server = NettyServerBuilder.forPort(0).addService(fakeServer).build().start();
      ManagedChannel channel =
          NettyChannelBuilder.forAddress("localhost", server.getPort()).usePlaintext().build();
      V1DispatcherGrpc.V1DispatcherStub stub = V1DispatcherGrpc.newStub(channel);
      V1DurableWaitChannel waitChannel = new V1DurableWaitChannel(stub, "worker-netty-conc-r" + r);
      waitChannel.start();
      assertThat(fakeServer.awaitRegisterWorker(HANDSHAKE_TIMEOUT_SECONDS))
          .as("round=%d register_worker handshake should succeed", r)
          .isTrue();

      try {
        runOneRound(r, waitChannel, fakeServer, framerRaceErrors);
      } finally {

        try {
          waitChannel.stop();
        } catch (Exception e) {
          System.err.println("[round=" + r + "] waitChannel.stop() error: " + e);
        }
        channel.shutdown();
        if (!channel.awaitTermination(5, TimeUnit.SECONDS)) {
          System.err.println("[round=" + r + "] channel did not terminate within 5s");
        }
        server.shutdown();
        if (!server.awaitTermination(5, TimeUnit.SECONDS)) {
          System.err.println("[round=" + r + "] server did not terminate within 5s");
        }
      }
    }

    assertThat(framerRaceErrors)
        .as(
            "no MessageFramer concurrency race exception should occur on real netty transport (Failed to frame message / "
                + "null frame before EOS / BufferOverflowException). Any occurrence means sendLock is not effective.")
        .isEmpty();

    long elapsed = System.currentTimeMillis() - testStart;
    assertThat(elapsed)
        .as(
            "the whole test should complete within 120 seconds (no deadlock), actual elapsed %d ms",
            elapsed)
        .isLessThan(120_000L);
  }

  private void runOneRound(
      int round,
      V1DurableWaitChannel waitChannel,
      NoAckFakeV1Dispatcher fakeServer,
      List<String> framerRaceErrors)
      throws InterruptedException {
    List<Thread> virtualThreads = new ArrayList<>(CONCURRENCY);
    CountDownLatch allDone = new CountDownLatch(CONCURRENCY);

    for (int i = 0; i < CONCURRENCY; i++) {
      final int idx = i;
      Thread vt =
          Thread.startVirtualThread(
              () -> {
                try {
                  waitChannel.waitFor(
                      "netty-conc-r" + round + "-task-" + idx,
                      1,
                      List.of(WaitCondition.sleepFor(Duration.ofMinutes(1))));

                  synchronized (framerRaceErrors) {
                    framerRaceErrors.add(
                        "round="
                            + round
                            + " idx="
                            + idx
                            + " waitFor returned unexpectedly (should block waiting for ack)");
                  }
                } catch (HatchetStateException e) {

                  org.slf4j.LoggerFactory.getLogger(V1DurableWaitChannelNettyConcurrencyTest.class)
                      .atDebug()
                      .setCause(e)
                      .log("waitFor 以预期 HatchetStateException 退出（stop 后 failAllPending）");
                } catch (IllegalStateException e) {

                  org.slf4j.LoggerFactory.getLogger(V1DurableWaitChannelNettyConcurrencyTest.class)
                      .atDebug()
                      .setCause(e)
                      .log("waitFor 以预期 IllegalStateException 退出（stream half-closed 竟态）");
                } catch (StatusRuntimeException e) {

                  String msg = e.getMessage() == null ? "" : e.getMessage();
                  if (msg.contains("Failed to frame message")
                      || msg.contains("null frame before EOS")) {
                    synchronized (framerRaceErrors) {
                      framerRaceErrors.add(
                          "round=" + round + " idx=" + idx + " StatusRuntimeException: " + msg);
                    }
                  }

                } catch (Throwable e) {
                  Throwable cur = e;
                  while (cur != null) {
                    String msg = cur.getMessage() == null ? "" : cur.getMessage();
                    if (cur instanceof java.nio.BufferOverflowException
                        || msg.contains("Failed to frame message")
                        || msg.contains("null frame before EOS")) {
                      synchronized (framerRaceErrors) {
                        framerRaceErrors.add(
                            "round="
                                + round
                                + " idx="
                                + idx
                                + " framer race exception: "
                                + cur.getClass().getSimpleName()
                                + ": "
                                + msg);
                      }
                      break;
                    }
                    cur = cur.getCause();
                  }

                } finally {
                  allDone.countDown();
                }
              });
      virtualThreads.add(vt);
    }

    long deadline = System.currentTimeMillis() + ROUND_ENQUEUE_TIMEOUT_SECONDS * 1000L;
    while (System.currentTimeMillis() < deadline) {
      if (fakeServer.waitForRequests.size() >= CONCURRENCY) {
        break;
      }
      Thread.sleep(10);
    }
    assertThat(fakeServer.waitForRequests.size())
        .as(
            "all %d concurrent waitFor requests of round=%d should be enqueued, none lost. "
                + "If a framer race already fired (stream error), requests cannot all be sent - check framerRaceErrors=%s",
            round, CONCURRENCY, framerRaceErrors)
        .isEqualTo(CONCURRENCY);

    waitChannel.stop();

    assertThat(allDone.await(ROUND_DRAIN_TIMEOUT_SECONDS, TimeUnit.SECONDS))
        .as(
            "the %d virtual threads of round=%d should all exit within %ds after stop (no deadlock)",
            round, CONCURRENCY, ROUND_DRAIN_TIMEOUT_SECONDS)
        .isTrue();
    for (Thread vt : virtualThreads) {
      vt.join(1_000);
      assertThat(vt.isAlive())
          .as("round=%d virtual thread should have exited after join (no deadlock)", round)
          .isFalse();
    }
  }

  static final class NoAckFakeV1Dispatcher extends V1DispatcherGrpc.V1DispatcherImplBase {

    private final AtomicReference<StreamObserver<V1DispatcherProto.DurableTaskResponse>>
        responseObserverRef = new AtomicReference<>();
    private final CountDownLatch registerWorkerLatch = new CountDownLatch(1);

    private final ConcurrentHashMap<String, V1DispatcherProto.DurableTaskWaitForRequest>
        waitForRequests = new ConcurrentHashMap<>();

    @Override
    public StreamObserver<V1DispatcherProto.DurableTaskRequest> durableTask(
        StreamObserver<V1DispatcherProto.DurableTaskResponse> responseObserver) {
      responseObserverRef.set(responseObserver);
      return new StreamObserver<>() {
        @Override
        public void onNext(V1DispatcherProto.DurableTaskRequest request) {
          if (request.hasRegisterWorker()) {
            responseObserver.onNext(
                V1DispatcherProto.DurableTaskResponse.newBuilder()
                    .setRegisterWorker(
                        V1DispatcherProto.DurableTaskResponseRegisterWorker.newBuilder()
                            .setWorkerId(request.getRegisterWorker().getWorkerId())
                            .build())
                    .build());
            registerWorkerLatch.countDown();
          } else if (request.hasWaitFor()) {
            V1DispatcherProto.DurableTaskWaitForRequest wf = request.getWaitFor();
            String key = wf.getDurableTaskExternalId() + ":" + wf.getInvocationCount();

            waitForRequests.put(key, wf);
            if (FAKE_SERVER_PROCESS_DELAY_MS > 0) {
              Thread.startVirtualThread(
                  () -> {
                    try {
                      Thread.sleep(FAKE_SERVER_PROCESS_DELAY_MS);
                    } catch (InterruptedException e) {
                      Thread.currentThread().interrupt();
                    }
                  });
            }
          }

        }

        @Override
        public void onError(Throwable t) {

        }

        @Override
        public void onCompleted() {

        }
      };
    }

    boolean awaitRegisterWorker(long timeoutSeconds) throws InterruptedException {
      return registerWorkerLatch.await(timeoutSeconds, TimeUnit.SECONDS);
    }
  }
}
