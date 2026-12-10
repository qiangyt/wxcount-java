/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;
import tools.jackson.core.type.TypeReference;

public final class DefaultLogsClient implements LogsClient {

  private static final TypeReference<List<LogDto>> LIST_TYPE_REF = new TypeReference<>() {};

  private final HatchetRestTransport transport;

  public DefaultLogsClient(HatchetRestTransport transport) {
    this.transport = transport;
  }

  @Override
  public List<LogDto> list(String runId) {
    return transport.get(
        "/api/v1/logs?run_id=" + HatchetRestTransport.encodeQueryParam(runId), LIST_TYPE_REF);
  }

  @Override
  public List<LogDto> list(String runId, String action, String actor) {
    StringBuilder path = new StringBuilder("/api/v1/logs?run_id=");
    if (runId != null) {
      path.append(HatchetRestTransport.encodeQueryParam(runId));
    }
    if (action != null) {
      path.append("&action=").append(HatchetRestTransport.encodeQueryParam(action));
    }
    if (actor != null) {
      path.append("&actor=").append(HatchetRestTransport.encodeQueryParam(actor));
    }
    return transport.get(path.toString(), LIST_TYPE_REF);
  }
}
