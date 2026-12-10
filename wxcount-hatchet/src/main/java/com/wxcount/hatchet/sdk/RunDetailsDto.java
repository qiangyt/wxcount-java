/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record RunDetailsDto(
    String runId,
    HatchetRunStatus status,
    boolean evicted,
    boolean done,
    List<TaskRunDetailsDto> taskRuns) {}
