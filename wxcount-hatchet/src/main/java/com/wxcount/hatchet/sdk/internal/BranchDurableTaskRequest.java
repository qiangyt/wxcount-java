/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk.internal;

record BranchDurableTaskRequest(String taskExternalId, long nodeId, long branchId) {}
