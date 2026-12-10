/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.ScheduleBulkDeleteResult;
import com.wxcount.hatchet.sdk.ScheduleCreateOpts;
import com.wxcount.hatchet.sdk.ScheduleDto;
import com.wxcount.hatchet.sdk.ScheduleListResponse;
import com.wxcount.hatchet.sdk.SchedulesClient;
import java.util.List;
import java.util.Locale;
import tools.jackson.core.type.TypeReference;

public final class DefaultSchedulesClient implements SchedulesClient {

  private static final TypeReference<ScheduleListResponse> LIST_TYPE_REF = new TypeReference<>() {};

  private final HatchetRestTransport transport;
  private final String tenantId;

  public DefaultSchedulesClient(HatchetRestTransport transport, String tenantId) {
    this.transport = transport;
    this.tenantId = tenantId;
  }

  @Override
  public ScheduleDto create(String workflowName, ScheduleCreateOpts opts) {
    requireTenantId();

    String workflowSegment =
        HatchetRestTransport.encodeQueryParam(workflowName.toLowerCase(Locale.ROOT));
    return transport.post(
        "/api/v1/tenants/"
            + HatchetRestTransport.encodeQueryParam(tenantId)
            + "/workflows/"
            + workflowSegment
            + "/scheduled",
        opts,
        ScheduleDto.class);
  }

  @Override
  public List<ScheduleDto> list() {
    requireTenantId();
    ScheduleListResponse response = transport.get(scheduledPath(""), LIST_TYPE_REF);
    return response.rows() == null ? List.of() : response.rows();
  }

  @Override
  public List<ScheduleDto> list(String workflowId) {
    requireTenantId();

    ScheduleListResponse response =
        transport.get(
            scheduledPath("?workflowId=" + HatchetRestTransport.encodeQueryParam(workflowId)),
            LIST_TYPE_REF);
    return response.rows() == null ? List.of() : response.rows();
  }

  @Override
  public ScheduleDto get(String id) {
    requireTenantId();
    return transport.get(
        scheduledPath("/" + HatchetRestTransport.encodeQueryParam(id)), ScheduleDto.class);
  }

  @Override
  public ScheduleDto update(String id, String triggerAt) {
    requireTenantId();

    return transport.patch(
        scheduledPath("/" + HatchetRestTransport.encodeQueryParam(id)),
        new ScheduleTriggerAtRequest(triggerAt),
        ScheduleDto.class);
  }

  @Override
  public boolean delete(String id) {
    requireTenantId();
    transport.delete(scheduledPath("/" + HatchetRestTransport.encodeQueryParam(id)), Void.class);
    return true;
  }

  @Override
  public ScheduleBulkDeleteResult bulkDelete(List<String> scheduledRunIds) {
    requireTenantId();
    if (scheduledRunIds == null || scheduledRunIds.isEmpty()) {
      throw new HatchetArgumentException(
          "scheduledRunIds must contain 1-500 ids for bulk-delete (got null or empty)");
    }
    if (scheduledRunIds.size() > 500) {
      throw new HatchetArgumentException(
          "scheduledRunIds must contain 1-500 ids for bulk-delete (got "
              + scheduledRunIds.size()
              + ")");
    }

    return transport.post(
        scheduledPath("/bulk-delete"),
        new ScheduleBulkDeleteRequest(scheduledRunIds),
        ScheduleBulkDeleteResult.class);
  }

  private String scheduledPath(String suffix) {

    return "/api/v1/tenants/"
        + HatchetRestTransport.encodeQueryParam(tenantId)
        + "/workflows/scheduled"
        + suffix;
  }

  private void requireTenantId() {
    HatchetRestTransport.requireTenantId(tenantId, "schedules client");
  }

  private record ScheduleTriggerAtRequest(String triggerAt) {}

  private record ScheduleBulkDeleteRequest(List<String> scheduledWorkflowRunIds) {}
}
