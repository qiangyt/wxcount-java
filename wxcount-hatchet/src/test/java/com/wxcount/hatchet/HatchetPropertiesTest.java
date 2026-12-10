/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationProperties;

import static org.assertj.core.api.Assertions.assertThat;

class HatchetPropertiesTest {

  @Test
  void defaults_shouldMatchSpec() {
    var props = new HatchetProperties();
    assertThat(props.isEnabled()).isFalse();
    assertThat(props.getHost()).isEqualTo("localhost");
    assertThat(props.getPort()).isEqualTo(7077);
    assertThat(props.getToken()).isNull();
    assertThat(props.getHeartbeatInterval()).isEqualTo(Duration.ofSeconds(5));
    assertThat(props.getTls()).isNotNull();
    assertThat(props.getTls().isEnabled()).isFalse();
  }

  @Test
  void enabled_shouldBeSettable() {
    var props = new HatchetProperties();
    props.setEnabled(true);
    assertThat(props.isEnabled()).isTrue();
  }

  @Test
  void customConnection_shouldBeSettable() {
    var props = new HatchetProperties();
    props.setHost("hatchet");
    props.setPort(7078);
    assertThat(props.getHost()).isEqualTo("hatchet");
    assertThat(props.getPort()).isEqualTo(7078);
  }

  @Test
  void token_shouldBeSettable() {
    var props = new HatchetProperties();
    props.setToken("Bearer abc123");
    assertThat(props.getToken()).isEqualTo("Bearer abc123");
  }

  @Test
  void tlsEnabled_shouldBeSettable() {
    var props = new HatchetProperties();
    props.setTls(new HatchetProperties.Tls());
    props.getTls().setEnabled(true);
    assertThat(props.getTls().isEnabled()).isTrue();
  }

  @Test
  void heartbeatInterval_shouldBeSettable() {
    var props = new HatchetProperties();
    props.setHeartbeatInterval(Duration.ofSeconds(10));
    assertThat(props.getHeartbeatInterval()).isEqualTo(Duration.ofSeconds(10));
  }

  @Test
  void configurationPropertiesPrefix_shouldBeWxcountFrameworkHatchet() {
    var annotation = HatchetProperties.class.getAnnotation(ConfigurationProperties.class);
    assertThat(annotation).isNotNull();
    assertThat(annotation.prefix()).isEqualTo("wxcount.hatchet");
  }
}
