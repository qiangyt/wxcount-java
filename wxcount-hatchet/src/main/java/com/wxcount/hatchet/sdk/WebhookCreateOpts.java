package com.wxcount.hatchet.sdk;

import java.util.List;

public record WebhookCreateOpts(String name, String url, List<String> workflowIds) {}
