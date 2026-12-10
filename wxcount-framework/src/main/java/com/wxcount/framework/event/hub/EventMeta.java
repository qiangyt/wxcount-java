/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.event.hub;

public class EventMeta {

  private final String key;

  private final long timestamp;

  private final String sourceInstanceId;

  private final int chainDepth;

  public EventMeta(String key, long timestamp, String sourceInstanceId, int chainDepth) {
    this.key = key;
    this.timestamp = timestamp;
    this.sourceInstanceId = sourceInstanceId;
    this.chainDepth = chainDepth;
  }

  public String getKey() {
    return key;
  }

  public long getTimestamp() {
    return timestamp;
  }

  public String getSourceInstanceId() {
    return sourceInstanceId;
  }

  public int getChainDepth() {
    return chainDepth;
  }

  static String getInstanceId() {
    String instanceId = System.getenv("INSTANCE_ID");

    return instanceId != null ? instanceId : "default";
  }
}
