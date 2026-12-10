/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

record BranchDurableTaskRequest(String taskExternalId, long nodeId, long branchId) {}
