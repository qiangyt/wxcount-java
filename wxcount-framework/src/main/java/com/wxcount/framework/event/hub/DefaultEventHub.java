/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BusinessException;

public class DefaultEventHub implements EventHub {

  private final DispatchEngine dispatchEngine;

  public DefaultEventHub(DispatchEngine dispatchEngine) {
    this.dispatchEngine = dispatchEngine;
  }

  @Override
  public void publish(Object event) {

    DomainEventDef def = resolveDomainEventDef(event);

    if (def.afterCommit()) {
      dispatchEngine.publishWithAfterCommit(event, def);
    } else {
      dispatchEngine.dispatch(event, def);
    }
  }

  private DomainEventDef resolveDomainEventDef(Object event) {
    if (event == null) {
      throw new BusinessException(SystemErrorCode.INVALID_ARGUMENT, "event must not be null");
    }

    Class<?> eventClass = event.getClass();
    DomainEvent annotation = eventClass.getAnnotation(DomainEvent.class);

    if (annotation == null) {

      return new DomainEventDef(
          "unknown", EventScope.IN_PROCESS, EventCast.MULTICAST, UnicastStrategy.SOLE, false, true);
    }

    return new DomainEventDef(
        annotation.key(),
        annotation.scope(),
        annotation.cast(),
        annotation.unicast(),
        annotation.durable(),
        annotation.afterCommit());
  }
}
