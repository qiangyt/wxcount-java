package com.wxcount.framework.hatchet;

import com.wxcount.framework.hatchet.sdk.DurableEvictionManager;

public interface DurableWaitHook {

  void onWaitStart(String taskId, int invocationCount, String waitKind, String resourceId);

  void onWaitEnd(String taskId, int invocationCount);

  default void onServerEvict(String taskId, int invocationCount) {

  }
}
