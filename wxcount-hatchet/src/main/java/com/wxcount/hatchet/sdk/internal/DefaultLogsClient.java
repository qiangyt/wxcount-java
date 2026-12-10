/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.LogDto;
import com.wxcount.hatchet.sdk.LogLineListResponse;
import com.wxcount.hatchet.sdk.LogListOpts;
import com.wxcount.hatchet.sdk.LogsClient;
import java.util.List;
import tools.jackson.core.type.TypeReference;

public final class DefaultLogsClient implements LogsClient {

  private static final TypeReference<LogLineListResponse> LOG_LIST_TYPE_REF =
      new TypeReference<>() {};

  private final HatchetRestTransport transport;
  private final String tenantId;

  public DefaultLogsClient(HatchetRestTransport transport, String tenantId) {
    this.transport = transport;
    this.tenantId = tenantId;
  }

  @Override
  public List<LogDto> list(String taskExternalId) {
    return list(taskExternalId, null);
  }

  @Override
  public List<LogDto> list(String taskExternalId, LogListOpts opts) {

    HatchetRestTransport.requireTenantId(tenantId, "logs list");
    StringBuilder query = new StringBuilder(64);
    if (taskExternalId != null) {

      appendQueryPair(query, "taskExternalIds", taskExternalId);
    }
    if (opts != null) {
      appendOpts(query, opts);
    }
    StringBuilder path = new StringBuilder(160);
    path.append("/api/v1/stable/tenants/")
        .append(HatchetRestTransport.encodeQueryParam(tenantId))
        .append("/logs");
    if (!query.isEmpty()) {
      path.append('?').append(query);
    }
    LogLineListResponse response = transport.get(path.toString(), LOG_LIST_TYPE_REF);
    return response.rows() == null ? List.of() : response.rows();
  }

  private void appendOpts(StringBuilder query, LogListOpts opts) {
    appendRangeOpts(query, opts);
    if (opts.levels() != null) {
      for (LogListOpts.LogLevel level : opts.levels()) {
        appendQueryPair(query, "levels", level.name());
      }
    }
    appendOrderOpts(query, opts);
  }

  private void appendRangeOpts(StringBuilder query, LogListOpts opts) {
    if (opts.limit() != null) {
      appendQueryPair(query, "limit", String.valueOf(opts.limit()));
    }
    if (opts.since() != null) {
      appendQueryPair(query, "since", opts.since());
    }
    if (opts.until() != null) {
      appendQueryPair(query, "until", opts.until());
    }
    if (opts.search() != null) {
      appendQueryPair(query, "search", opts.search());
    }
  }

  private void appendOrderOpts(StringBuilder query, LogListOpts opts) {
    if (opts.orderByDirection() != null) {
      appendQueryPair(query, "order_by_direction", opts.orderByDirection().name());
    }
    if (opts.attempt() != null) {
      appendQueryPair(query, "attempt", String.valueOf(opts.attempt()));
    }
  }

  private void appendQueryPair(StringBuilder query, String key, String value) {
    if (!query.isEmpty()) {
      query.append('&');
    }
    query.append(key).append('=').append(HatchetRestTransport.encodeQueryParam(value));
  }
}
