package com.wxcount.framework.hatchet.sdk;

import java.util.List;

public interface RateLimitsClient {

  RateLimitDto upsert(RateLimitCreateOpts opts);

  List<RateLimitDto> list();

  List<RateLimitDto> list(String workflowId);
}
