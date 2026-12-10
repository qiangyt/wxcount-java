/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

@DisplayName("DefaultDispatchEngine durable/CROSS_PROCESS fail-fast tests")
class DefaultDispatchEngineTest {

  private static DefaultDispatchEngine newEngine() {
    return new DefaultDispatchEngine(
        mock(ApplicationEventPublisher.class),
        new SubscriberRegistry(),
        mock(UnicastSelector.class),
        8);
  }

  @Test
  @DisplayName(
      "declaring durable=true should throw EventHubException instead of degrading silently")
  void durableDeclaration_failsFast() {
    var engine = newEngine();
    var def =
        new DomainEventDef(
            "test.durable",
            EventScope.IN_PROCESS,
            EventCast.MULTICAST,
            UnicastStrategy.SOLE,
            true,
            true);

    assertThatThrownBy(() -> engine.dispatch(new Object(), def))
        .isInstanceOf(EventHubException.class)
        .hasMessageContaining("durable not implemented")
        .satisfies(
            e ->
                assertThat(((EventHubException) e).getErrorCode())
                    .isEqualTo(EventHubErrorCode.EVENT_NOT_IMPLEMENTED));
  }

  @Test
  @DisplayName(
      "declaring scope=CROSS_PROCESS without a transport publisher should fail fast with assembly hint")
  void crossProcessDeclaration_failsFast() {
    var engine = newEngine();
    var def =
        new DomainEventDef(
            "test.cross",
            EventScope.CROSS_PROCESS,
            EventCast.MULTICAST,
            UnicastStrategy.SOLE,
            false,
            true);

    assertThatThrownBy(() -> engine.dispatch(new Object(), def))
        .isInstanceOf(EventHubException.class)
        .hasMessageContaining("cross-process transport not configured")
        .hasMessageContaining("rabbitmq")
        .satisfies(
            e ->
                assertThat(((EventHubException) e).getErrorCode())
                    .isEqualTo(EventHubErrorCode.EVENT_NOT_IMPLEMENTED));
  }
}
