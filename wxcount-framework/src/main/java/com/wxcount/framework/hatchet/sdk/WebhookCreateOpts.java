package com.wxcount.framework.hatchet.sdk;

import java.util.List;

public record WebhookCreateOpts(String name, String url, List<String> workflowIds) {}
