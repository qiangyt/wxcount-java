package com.wxcount.framework.hatchet.sdk;

record BranchDurableTaskRequest(String taskExternalId, long nodeId, long branchId) {}
