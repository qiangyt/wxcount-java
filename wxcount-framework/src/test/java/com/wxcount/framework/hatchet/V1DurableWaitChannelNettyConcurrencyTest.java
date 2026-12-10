package com.wxcount.framework.hatchet;

import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import com.wxcount.framework.hatchet.sdk.HatchetStateException;
import com.wxcount.framework.hatchet.sdk.WaitCondition;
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
          .as("round=%d register_worker 握手应成功", r)
          .isTrue();

      try {
        runOneRound(r, waitChannel, fakeServer, framerRaceErrors);
      } finally {

        try {
          waitChannel.stop();
        } catch (Exception e) {
          System.err.println("[round=" + r + "] waitChannel.stop() 异常: " + e);
        }
        channel.shutdown();
        if (!channel.awaitTermination(5, TimeUnit.SECONDS)) {
          System.err.println("[round=" + r + "] channel 未在 5s 内终止");
        }
        server.shutdown();
        if (!server.awaitTermination(5, TimeUnit.SECONDS)) {
          System.err.println("[round=" + r + "] server 未在 5s 内终止");
        }
      }
    }

    assertThat(framerRaceErrors)
        .as(
            "真 netty transport 下应无 MessageFramer 并发竟争异常（Failed to frame message / "
                + "null frame before EOS / BufferOverflowException）。出现即说明 sendLock 未生效。")
        .isEmpty();

    long elapsed = System.currentTimeMillis() - testStart;
    assertThat(elapsed).as("整个测试应在 120 秒内完成（未死锁），实际耗时 %d ms", elapsed).isLessThan(120_000L);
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
                        "round=" + round + " idx=" + idx + " waitFor 意外返回（应阻塞等 ack）");
                  }
                } catch (HatchetStateException e) {

                } catch (IllegalStateException e) {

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
                                + " framer 竟争异常: "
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
            "round=%d 的 %d 个并发 waitFor 请求应全部入队，无丢失。"
                + "若 framer 竞争已触发（stream error），请求会发不完——检查 framerRaceErrors=%s",
            round, CONCURRENCY, framerRaceErrors)
        .isEqualTo(CONCURRENCY);

    waitChannel.stop();

    assertThat(allDone.await(ROUND_DRAIN_TIMEOUT_SECONDS, TimeUnit.SECONDS))
        .as(
            "round=%d 的 %d 个虚拟线程应在 stop 后 %ds 内全部退出（未死锁）",
            round, CONCURRENCY, ROUND_DRAIN_TIMEOUT_SECONDS)
        .isTrue();
    for (Thread vt : virtualThreads) {
      vt.join(1_000);
      assertThat(vt.isAlive()).as("round=%d 虚拟线程应在 join 后退出（未死锁）", round).isFalse();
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
