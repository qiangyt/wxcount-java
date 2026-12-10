package com.wxcount.hatchet.sdk;

public record WorkflowDto(
    String id, String name, String version, Long createdAt, Long updatedAt, Boolean isActive) {}
