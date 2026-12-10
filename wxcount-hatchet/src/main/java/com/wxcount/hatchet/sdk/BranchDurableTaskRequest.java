/*
 * Copyright (c) 2026 tangka
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

record BranchDurableTaskRequest(String taskExternalId, long nodeId, long branchId) {}
