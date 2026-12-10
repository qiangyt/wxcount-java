package com.wxcount.framework.infra.llm;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LlmPropertiesTest {

  @Test
  @DisplayName("默认 enabled=true")
  void defaultEnabledIsTrue() {
    var props = new LlmProperties();
    assertThat(props.isEnabled()).isTrue();
  }

  @Test
  @DisplayName("默认 health.timeoutSeconds=10")
  void defaultTimeoutSecondsIsTen() {
    var props = new LlmProperties();
    assertThat(props.getHealth().getTimeoutSeconds()).isEqualTo(10);
  }

  @Test
  @DisplayName("默认 health.probeModel 为 null（用 ChatModel 默认模型）")
  void defaultProbeModelIsNull() {
    var props = new LlmProperties();
    assertThat(props.getHealth().getProbeModel()).isNull();
  }

  @Test
  @DisplayName("可自定义 enabled / probeModel / timeoutSeconds")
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
