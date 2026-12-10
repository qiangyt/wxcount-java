/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.ArrayList;
import java.util.List;

public class FakeDurableWaitChannel implements DurableWaitChannel {

  public List<WaitCondition> lastConditions = new ArrayList<>();
  public WaitResult nextResult = WaitResult.sleep();

  @Override
  public WaitResult waitFor(List<WaitCondition> conditions) {
    this.lastConditions = new ArrayList<>(conditions);
    return nextResult;
  }
}
