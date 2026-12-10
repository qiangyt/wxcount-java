/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.time.Duration;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EvictionPolicyTest {

  @Test
  void defaultValues_shouldHaveTtlOf15Minutes() {
    EvictionPolicy policy = EvictionPolicy.defaultPolicy();

    assertThat(policy.ttl()).isEqualTo(Duration.ofMinutes(15));
  }

  @Test
  void defaultValues_shouldAllowCapacityEviction() {
    EvictionPolicy policy = EvictionPolicy.defaultPolicy();

    assertThat(policy.allowCapacityEviction()).isTrue();
  }

  @Test
  void defaultValues_shouldHavePriorityZero() {
    EvictionPolicy policy = EvictionPolicy.defaultPolicy();

    assertThat(policy.priority()).isZero();
  }

  @Test
  void builder_shouldConstructCustomTtl() {
    EvictionPolicy policy = EvictionPolicy.builder().ttl(Duration.ofMinutes(5)).build();

    assertThat(policy.ttl()).isEqualTo(Duration.ofMinutes(5));
  }

  @Test
  void builder_shouldConstructCustomAllowCapacityEviction() {
    EvictionPolicy policy = EvictionPolicy.builder().allowCapacityEviction(false).build();

    assertThat(policy.allowCapacityEviction()).isFalse();
  }

  @Test
  void builder_shouldConstructCustomPriority() {
    EvictionPolicy policy = EvictionPolicy.builder().priority(1).build();

    assertThat(policy.priority()).isEqualTo(1);
  }

  @Test
  void builder_shouldConstructFullPolicy() {
    EvictionPolicy policy =
        EvictionPolicy.builder()
            .ttl(Duration.ofMinutes(5))
            .allowCapacityEviction(true)
            .priority(1)
            .build();

    assertThat(policy.ttl()).isEqualTo(Duration.ofMinutes(5));
    assertThat(policy.allowCapacityEviction()).isTrue();
    assertThat(policy.priority()).isEqualTo(1);
  }

  @Test
  void recordFields_shouldBeImmutableAndValueEqual() {
    EvictionPolicy policy1 =
        EvictionPolicy.builder()
            .ttl(Duration.ofMinutes(5))
            .allowCapacityEviction(false)
            .priority(2)
            .build();
    EvictionPolicy policy2 =
        EvictionPolicy.builder()
            .ttl(Duration.ofMinutes(5))
            .allowCapacityEviction(false)
            .priority(2)
            .build();

    assertThat(policy2).isNotSameAs(policy1);
    assertThat(policy2).isEqualTo(policy1);
    assertThat(policy2.hashCode()).isEqualTo(policy1.hashCode());
  }

  @Test
  void builder_buildShouldReturnNewInstance() {
    EvictionPolicy policy1 = EvictionPolicy.defaultPolicy();
    EvictionPolicy policy2 = EvictionPolicy.builder().build();

    assertThat(policy2).isNotSameAs(policy1);
    assertThat(policy2.ttl()).isEqualTo(policy1.ttl());
    assertThat(policy2.allowCapacityEviction()).isEqualTo(policy1.allowCapacityEviction());
    assertThat(policy2.priority()).isEqualTo(policy1.priority());
  }

  @Test
  void builder_invalidInput_shouldThrow() {

    assertThatThrownBy(() -> EvictionPolicy.builder().ttl(null).build())
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("ttl");

    assertThatThrownBy(() -> EvictionPolicy.builder().ttl(Duration.ZERO).build())
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("ttl");

    assertThatThrownBy(() -> EvictionPolicy.builder().ttl(Duration.ofMinutes(-1)).build())
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("ttl");

    assertThatThrownBy(() -> EvictionPolicy.builder().priority(-1).build())
        .isInstanceOf(HatchetArgumentException.class)
        .hasMessageContaining("priority");
  }
}
