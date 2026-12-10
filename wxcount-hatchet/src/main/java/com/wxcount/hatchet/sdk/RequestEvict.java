package com.wxcount.hatchet.sdk;

@FunctionalInterface
public interface RequestEvict {

  void request(String key, DurableRunRecord record);
}
