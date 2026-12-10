package com.wxcount.framework.hatchet.sdk;

public record TaskRunDetailsDto(
    String taskExternalId, String readableId, HatchetRunStatus status, boolean evicted) {}
