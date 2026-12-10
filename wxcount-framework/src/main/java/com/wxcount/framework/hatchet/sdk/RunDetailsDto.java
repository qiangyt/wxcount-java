package com.wxcount.framework.hatchet.sdk;

import java.util.List;

public record RunDetailsDto(
    String runId,
    HatchetRunStatus status,
    boolean evicted,
    boolean done,
    List<TaskRunDetailsDto> taskRuns) {}
