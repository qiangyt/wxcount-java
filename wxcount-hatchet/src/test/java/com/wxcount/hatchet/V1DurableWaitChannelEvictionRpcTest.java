/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.hatchet.v1.dispatcher.V1DispatcherGrpc;
import com.hatchet.v1.dispatcher.V1DispatcherProto;
import com.wxcount.hatchet.sdk.HatchetRpcException;
import com.wxcount.hatchet.sdk.HatchetStateException;
import io.grpc.stub.StreamObserver;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class V1DurableWaitChannelEvictionRpcTest {

  @Test
  void sendEvictInvocation_onNextThrows_wrapsAsHatchetRpcException() throws Exception {
    @SuppressWarnings("unchecked")
    StreamObserver<V1DispatcherProto.DurableTaskRequest> throwingStream =
        mock(StreamObserver.class);
    RuntimeException rpcWriteFailure = new IllegalStateException("ClientCall already cancelled");

    doThrow(rpcWriteFailure).when(throwingStream).onNext(any());

    @SuppressWarnings("unchecked")
    V1DispatcherGrpc.V1DispatcherStub stub = mock(V1DispatcherGrpc.V1DispatcherStub.class);
    when(stub.durableTask(any())).thenReturn(throwingStream);

    V1DurableWaitChannel channel = new V1DurableWaitChannel(stub, "worker-rpc-test");

    injectRequestStream(channel, throwingStream);

    assertThatThrownBy(() -> channel.sendEvictInvocation("task-rpc", 1, "ttl-expired"))
        .isInstanceOf(HatchetRpcException.class)
        .isNotInstanceOf(HatchetStateException.class)
        .hasMessageContaining("evict_invocation onNext failed")
        .hasMessageContaining("task-rpc")
        .hasCauseInstanceOf(RuntimeException.class);

    channel.stop();
  }

  @Test
  void sendEvictInvocation_channelNotStarted_throwsHatchetStateException() {
    @SuppressWarnings("unchecked")
    V1DispatcherGrpc.V1DispatcherStub stub = mock(V1DispatcherGrpc.V1DispatcherStub.class);
    V1DurableWaitChannel channel = new V1DurableWaitChannel(stub, "worker-not-started");

    assertThatThrownBy(() -> channel.sendEvictInvocation("task-not-started", 1, null))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining("not started");
  }

  @SuppressWarnings("PMD.AvoidAccessibilityAlteration")
  private static void injectRequestStream(
      V1DurableWaitChannel channel, StreamObserver<V1DispatcherProto.DurableTaskRequest> stream)
      throws Exception {
    Field f = V1DurableWaitChannel.class.getDeclaredField("requestStream");
    f.setAccessible(true);
    f.set(channel, stream);

  }
}
