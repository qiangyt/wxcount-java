/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public record ScheduleBulkDeleteResult(List<String> deletedIds, List<BulkError> errors) {

  public record BulkError(String id, String error) {}
}
