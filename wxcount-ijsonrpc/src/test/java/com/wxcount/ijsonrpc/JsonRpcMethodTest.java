/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.ijsonrpc;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonRpcMethodTest {

  @Test
  void parsesTwoSegments() {
    JsonRpcMethod m = JsonRpcMethod.of("slot.acquire");
    assertThat(m.serviceName()).isEqualTo("slot");
    assertThat(m.methodName()).isEqualTo("acquire");
  }

  @Test
  void parsesDottedService() {
    JsonRpcMethod m = JsonRpcMethod.of("a.b.method");
    assertThat(m.serviceName()).isEqualTo("a.b");
    assertThat(m.methodName()).isEqualTo("method");
  }

  @Test
  void rejectsNoDot() {
    assertThatThrownBy(() -> JsonRpcMethod.of("method")).isInstanceOf(JsonRpcException.class);
  }

  @Test
  void rejectsLeadingDot() {
    assertThatThrownBy(() -> JsonRpcMethod.of(".method")).isInstanceOf(JsonRpcException.class);
  }

  @Test
  void rejectsTrailingDot() {
    assertThatThrownBy(() -> JsonRpcMethod.of("service.")).isInstanceOf(JsonRpcException.class);
  }

  @Test
  void rejectsNull() {
    assertThatThrownBy(() -> JsonRpcMethod.of(null)).isInstanceOf(JsonRpcException.class);
  }
}
