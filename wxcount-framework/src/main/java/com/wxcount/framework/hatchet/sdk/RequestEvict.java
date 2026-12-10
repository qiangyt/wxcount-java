package com.wxcount.framework.hatchet.sdk;

@FunctionalInterface
public interface RequestEvict {

  void request(String key, DurableRunRecord record);
}
