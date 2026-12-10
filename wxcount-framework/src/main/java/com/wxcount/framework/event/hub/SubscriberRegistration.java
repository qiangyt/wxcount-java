/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import java.lang.reflect.Method;

public record SubscriberRegistration(
    Object bean, Method method, Class<?> eventType, ExecMode execMode, int priority) {

  public void invoke(Object evt, DomainEventDef def, int chainDepth) {
    try {
      invokeInternal(evt, def, chainDepth);
    } catch (java.lang.reflect.InvocationTargetException e) {
      handleInvocationTargetException(e);
    } catch (IllegalAccessException e) {
      throw new SystemException(
          SystemErrorCode.ILLEGAL_STATE, "Failed to invoke handler: " + method, e);
    }
  }

  private void handleInvocationTargetException(java.lang.reflect.InvocationTargetException e) {
    Throwable cause = e.getCause();
    if (cause instanceof RuntimeException re) {
      throw re;
    }
    throw new SystemException(
        SystemErrorCode.ILLEGAL_STATE, "Handler execution failed: " + method, cause);
  }

  private void invokeInternal(Object evt, DomainEventDef def, int chainDepth)
      throws IllegalAccessException, java.lang.reflect.InvocationTargetException {
    int paramCount = method.getParameterCount();
    if (paramCount == 1) {
      method.invoke(bean, evt);
    } else if (paramCount == 2) {

      EventMeta meta =
          new EventMeta(
              def.key(), System.currentTimeMillis(), EventMeta.getInstanceId(), chainDepth);
      method.invoke(bean, evt, meta);
    } else {
      throw new SystemException(
          SystemErrorCode.ILLEGAL_STATE,
          "@Subscribe handler must have 1 or 2 parameters: " + method);
    }
  }

  public void invoke(Object evt, DomainEventDef def) {
    invoke(evt, def, 0);
  }
}
