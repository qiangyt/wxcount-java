/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record ScheduleBulkDeleteResult(List<String> deletedIds, List<BulkError> errors) {

  public record BulkError(String id, String error) {}
}
