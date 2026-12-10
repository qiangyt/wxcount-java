/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EventHubPropertiesTest {

  @Test
  @DisplayName(
      "Default values: enabled=true / asyncCorePoolSize=2 / asyncMaxPoolSize=8 / asyncQueueCapacity=256 / maxChainDepth=8")
  void testDefaultValues() {
    var props = new EventHubProperties();

    assertThat(props.isEnabled()).isTrue();
    assertThat(props.getAsyncCorePoolSize()).isEqualTo(2);
    assertThat(props.getAsyncMaxPoolSize()).isEqualTo(8);
    assertThat(props.getAsyncQueueCapacity()).isEqualTo(256);
    assertThat(props.getMaxChainDepth()).isEqualTo(8);
  }
}
