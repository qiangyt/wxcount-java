/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record ScheduleListResponse(List<ScheduleDto> rows, Pagination pagination) {

  public record Pagination(Integer currentPage, Integer nextPage, Integer numPages) {}
}
