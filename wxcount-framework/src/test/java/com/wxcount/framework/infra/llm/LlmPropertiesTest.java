/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.llm;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LlmPropertiesTest {

  @Test
  @DisplayName("default enabled=true")
  void defaultEnabledIsTrue() {
    var props = new LlmProperties();
    assertThat(props.isEnabled()).isTrue();
  }

  @Test
  @DisplayName("default health.timeoutSeconds=10")
  void defaultTimeoutSecondsIsTen() {
    var props = new LlmProperties();
    assertThat(props.getHealth().getTimeoutSeconds()).isEqualTo(10);
  }

  @Test
  @DisplayName("default health.probeModel is null (uses ChatModel default model)")
  void defaultProbeModelIsNull() {
    var props = new LlmProperties();
    assertThat(props.getHealth().getProbeModel()).isNull();
  }

  @Test
  @DisplayName("enabled / probeModel / timeoutSeconds are customizable")
  void customValuesAreRespected() {
    var props = new LlmProperties();
    props.setEnabled(false);
    props.getHealth().setProbeModel("cheap-alias");
    props.getHealth().setTimeoutSeconds(5);

    assertThat(props.isEnabled()).isFalse();
    assertThat(props.getHealth().getProbeModel()).isEqualTo("cheap-alias");
    assertThat(props.getHealth().getTimeoutSeconds()).isEqualTo(5);
  }
}
