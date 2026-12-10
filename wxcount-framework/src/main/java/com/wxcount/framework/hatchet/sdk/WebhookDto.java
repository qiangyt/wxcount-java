package com.wxcount.framework.hatchet.sdk;

import java.util.List;

public record WebhookDto(String id, String name, String url, List<String> workflowIds) {}
