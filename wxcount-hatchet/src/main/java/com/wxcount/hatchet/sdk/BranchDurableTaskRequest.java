package com.wxcount.hatchet.sdk;

record BranchDurableTaskRequest(String taskExternalId, long nodeId, long branchId) {}
