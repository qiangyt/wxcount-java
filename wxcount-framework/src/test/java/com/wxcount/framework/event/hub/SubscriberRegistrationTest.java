/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.wxcount.common.exception.SystemException;
import java.lang.reflect.Method;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("SubscriberRegistration")
class SubscriberRegistrationTest {

  private static DomainEventDef defWithKey(String key) {
    DomainEventDef def = mock(DomainEventDef.class);
    when(def.key()).thenReturn(key);
    return def;
  }

  static class OneParamHandler {
    Object received;

    @SuppressWarnings("unused")
    public void onEvent(Object evt) {
      this.received = evt;
    }
  }

  static class TwoParamHandler {
    Object receivedEvt;
    EventMeta receivedMeta;

    @SuppressWarnings("unused")
    public void onEvent(Object evt, EventMeta meta) {
      this.receivedEvt = evt;
      this.receivedMeta = meta;
    }
  }

  static class ThrowingHandler {
    @SuppressWarnings("unused")
    public void onEvent(Object evt) {
      throw new IllegalStateException("handler blew up");
    }
  }

  static class ThreeParamHandler {
    @SuppressWarnings("unused")
    public void onEvent(Object a, Object b, Object c) {}
  }

  @Test
  @DisplayName("1-param handler -> method.invoke(bean, evt), event object passed through")
  void invoke_oneParam() throws Exception {
    OneParamHandler bean = new OneParamHandler();
    Method m = OneParamHandler.class.getMethod("onEvent", Object.class);
    SubscriberRegistration reg =
        new SubscriberRegistration(bean, m, Object.class, ExecMode.SYNC, 0);

    reg.invoke("evt-1", defWithKey("k"), 0);

    assertThat(bean.received).isEqualTo("evt-1");
  }

  @Test
  @DisplayName(
      "2-param handler -> full EventMeta injected (key from def, chainDepth passed through)")
  void invoke_twoParam_injectsEventMeta() throws Exception {
    TwoParamHandler bean = new TwoParamHandler();
    Method m = TwoParamHandler.class.getMethod("onEvent", Object.class, EventMeta.class);
    SubscriberRegistration reg =
        new SubscriberRegistration(bean, m, Object.class, ExecMode.SYNC, 0);

    reg.invoke("evt-2", defWithKey("my-key"), 3);

    assertThat(bean.receivedEvt).isEqualTo("evt-2");
    assertThat(bean.receivedMeta).isNotNull();
    assertThat(bean.receivedMeta.getKey()).isEqualTo("my-key");
    assertThat(bean.receivedMeta.getChainDepth()).isEqualTo(3);
  }

  @Test
  @DisplayName("handler throws RuntimeException -> propagated as-is (not wrapped)")
  void invoke_runtimeException_propagates() throws Exception {
    ThrowingHandler bean = new ThrowingHandler();
    Method m = ThrowingHandler.class.getMethod("onEvent", Object.class);
    SubscriberRegistration reg =
        new SubscriberRegistration(bean, m, Object.class, ExecMode.SYNC, 0);

    assertThatThrownBy(() -> reg.invoke("x", defWithKey("k"), 0))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("handler blew up");
  }

  @Test
  @DisplayName("param count not 1/2 (3 params) -> SystemException (ILLEGAL_STATE)")
  void invoke_illegalParamCount_throws() throws Exception {
    ThreeParamHandler bean = new ThreeParamHandler();
    Method m =
        ThreeParamHandler.class.getMethod("onEvent", Object.class, Object.class, Object.class);
    SubscriberRegistration reg =
        new SubscriberRegistration(bean, m, Object.class, ExecMode.SYNC, 0);

    assertThatThrownBy(() -> reg.invoke("x", defWithKey("k"), 0))
        .isInstanceOf(SystemException.class);
  }
}
