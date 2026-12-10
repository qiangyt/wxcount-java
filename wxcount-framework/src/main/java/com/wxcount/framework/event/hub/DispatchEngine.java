/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

public interface DispatchEngine {

  void dispatch(Object event, DomainEventDef def);

  void dispatch(Object event, DomainEventDef def, int depth);

  void publishWithAfterCommit(Object event, DomainEventDef def);

  int currentChainDepth();
}
