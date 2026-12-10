/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

public record WaitResult(Type type, String eventKey, String payload) {

  public static WaitResult sleep() {
    return new WaitResult(Type.SLEEP, null, null);
  }

  public static WaitResult event(String eventKey, String payload) {
    if (eventKey == null || eventKey.isBlank()) {
      throw new HatchetArgumentException("eventKey must not be null or blank");
    }
    return new WaitResult(Type.EVENT, eventKey, payload);
  }

  public enum Type {

    SLEEP,

    EVENT
  }

  @Override
  public String toString() {
    if (type == Type.SLEEP) {
      return "Sleep[]";
    }
    return "Event[key=" + eventKey + ", payload=" + payload + "]";
  }
}
