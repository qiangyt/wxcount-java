/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

record BranchDurableTaskRequest(String taskExternalId, long nodeId, long branchId) {}
