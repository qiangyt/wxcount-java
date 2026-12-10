/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.internal.HatchetMetrics;
import io.grpc.ManagedChannel;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("HatchetWorkerBootstrap setter validation and observation wiring")
class HatchetWorkerBootstrapSettersTest {

  private ManagedChannel channel;

  @BeforeEach
  void setUp() {

    channel = InProcessChannelBuilder.forName("setters-test").directExecutor().build();
  }

  @AfterEach
  void tearDown() {
    channel.shutdownNow();
  }

  private HatchetWorkerBootstrap newBootstrap() {
    return new HatchetWorkerBootstrap(channel);
  }

  @Nested
  @DisplayName("parameter validation fail-fast")
  class SetterValidation {

    @Test
    @DisplayName("bindMetrics(null) → HatchetArgumentException")
    void bindMetrics_null_throws() {
      assertThatThrownBy(() -> newBootstrap().bindMetrics(null))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("metrics must not be null");
    }

    @Test
    @DisplayName("bindMetrics(non-null) → binds normally without throwing")
    void bindMetrics_nonNull_accepts() {
      HatchetWorkerBootstrap bootstrap = newBootstrap();
      assertThatCode(() -> bootstrap.bindMetrics(new HatchetMetrics(new SimpleMeterRegistry())))
          .doesNotThrowAnyException();
    }

    @Test
    @DisplayName(
        "setDurableSlots(0) / (-1) → HatchetArgumentException (engine never schedules onto a 0-capacity worker)")
    void setDurableSlots_nonPositive_throws() {
      HatchetWorkerBootstrap bootstrap = newBootstrap();
      assertThatThrownBy(() -> bootstrap.setDurableSlots(0))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("durableSlots must be positive");
      assertThatThrownBy(() -> bootstrap.setDurableSlots(-1))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("durableSlots must be positive");
    }

    @Test
    @DisplayName("setDurableSlots(positive) → accepted normally")
    void setDurableSlots_positive_accepts() {
      assertThatCode(() -> newBootstrap().setDurableSlots(10)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName(
        "setEngineVersionProbe(null) → HatchetArgumentException (null is an ambiguous injection; the setter should not be called)")
    void setEngineVersionProbe_null_throws() {
      assertThatThrownBy(() -> newBootstrap().setEngineVersionProbe(null))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("engineVersionProbe must not be null");
    }
  }

  @Nested
  @DisplayName("getTraceContextPropagator fallback")
  class TraceContextPropagatorFallback {

    @Test
    @DisplayName(
        "setter not injected → returns noOp (no error thrown; backward compatible with no OTel)")
    void notInjected_returnsNoOp() {
      HatchetWorkerBootstrap bootstrap = newBootstrap();

      assertThat(bootstrap.getTraceContextPropagator()).isNotNull();
    }

    @Test
    @DisplayName("injected → returns the injected instance (not noOp)")
    void injected_returnsSameInstance() {
      HatchetWorkerBootstrap bootstrap = newBootstrap();
      com.wxcount.hatchet.sdk.TraceContextPropagator propagator =
          Mockito.mock(com.wxcount.hatchet.sdk.TraceContextPropagator.class);

      bootstrap.setTraceContextPropagator(propagator);

      assertThat(bootstrap.getTraceContextPropagator()).isSameAs(propagator);
    }
  }

  @Nested
  @DisplayName("observation handler wiring")
  class ObservationWiring {

    private com.wxcount.hatchet.sdk.internal.HatchetObservationHandler nonNoOpHandler(
        Tracer tracer) {
      Span.Builder builder = Mockito.mock(Span.Builder.class);
      Mockito.when(builder.start()).thenReturn(Mockito.mock(Span.class));
      Mockito.when(tracer.spanBuilder()).thenReturn(builder);
      return new com.wxcount.hatchet.sdk.internal.HatchetObservationHandler(tracer);
    }

    @Test
    @DisplayName(
        "handler injected first, registry later → handler registers successfully and the observation opens a span on start")
    void registryAfterHandler_registersHandler() {
      Tracer tracer = Mockito.mock(Tracer.class);
      TraceContext parent = Mockito.mock(TraceContext.class);
      Mockito.when(parent.traceId()).thenReturn("trace-1");
      com.wxcount.hatchet.sdk.internal.HatchetObservationHandler handler = nonNoOpHandler(tracer);
      HatchetWorkerBootstrap bootstrap = newBootstrap();
      ObservationRegistry registry = ObservationRegistry.create();

      bootstrap.setHatchetObservationHandler(handler);
      bootstrap.setObservationRegistry(registry);

      Observation observation =
          Observation.createNotStarted(
              com.wxcount.hatchet.sdk.internal.HatchetObservationHandler.STEP_RUN_OBSERVATION_NAME,
              registry);
      observation.start();
      observation.stop();

      Mockito.verify(tracer).spanBuilder();
    }

    @Test
    @DisplayName(
        "registry injected first, handler later → handler registers successfully and the observation opens a span on start")
    void handlerAfterRegistry_registersHandler() {
      Tracer tracer = Mockito.mock(Tracer.class);
      com.wxcount.hatchet.sdk.internal.HatchetObservationHandler handler = nonNoOpHandler(tracer);
      HatchetWorkerBootstrap bootstrap = newBootstrap();
      ObservationRegistry registry = ObservationRegistry.create();

      bootstrap.setObservationRegistry(registry);
      bootstrap.setHatchetObservationHandler(handler);

      Observation observation =
          Observation.createNotStarted(
              com.wxcount.hatchet.sdk.internal.HatchetObservationHandler.STEP_RUN_OBSERVATION_NAME,
              registry);
      observation.start();
      observation.stop();

      Mockito.verify(tracer).spanBuilder();
    }

    @Test
    @DisplayName(
        "no-op handler → not registered (observation start opens no span, tracer never invoked)")
    void noOpHandler_notRegistered() {
      Tracer tracer = Mockito.mock(Tracer.class);
      HatchetWorkerBootstrap bootstrap = newBootstrap();
      ObservationRegistry registry = ObservationRegistry.create();

      bootstrap.setObservationRegistry(registry);
      bootstrap.setHatchetObservationHandler(
          com.wxcount.hatchet.sdk.internal.HatchetObservationHandler.noOp());

      Observation observation =
          Observation.createNotStarted(
              com.wxcount.hatchet.sdk.internal.HatchetObservationHandler.STEP_RUN_OBSERVATION_NAME,
              registry);
      observation.start();
      observation.stop();

      Mockito.verifyNoInteractions(tracer);
    }

    @Test
    @DisplayName("registry is null → no registration and no error thrown (OTel optional fail-open)")
    void nullRegistry_skipsRegistration() {
      assertThatCode(
              () -> {
                HatchetWorkerBootstrap bootstrap = newBootstrap();
                bootstrap.setHatchetObservationHandler(
                    com.wxcount.hatchet.sdk.internal.HatchetObservationHandler.noOp());
                bootstrap.setObservationRegistry(null);
              })
          .doesNotThrowAnyException();
    }
  }
}
