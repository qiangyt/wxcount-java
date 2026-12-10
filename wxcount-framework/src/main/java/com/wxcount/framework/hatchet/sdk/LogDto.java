package com.wxcount.framework.hatchet.sdk;

public record LogDto(
    String id, String runId, String action, String actor, String message, Long createdAt) {}
