/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;
import tools.jackson.core.type.TypeReference;

public final class DefaultSchedulesClient implements SchedulesClient {

  private static final TypeReference<List<ScheduleDto>> LIST_TYPE_REF = new TypeReference<>() {};

  private final HatchetRestTransport transport;

  public DefaultSchedulesClient(HatchetRestTransport transport) {
    this.transport = transport;
  }

  @Override
  public ScheduleDto create(ScheduleCreateOpts opts) {
    return transport.post("/api/v1/schedules", opts, ScheduleDto.class);
  }

  @Override
  public List<ScheduleDto> list() {
    return transport.get("/api/v1/schedules", LIST_TYPE_REF);
  }

  @Override
  public List<ScheduleDto> list(String workflowId) {
    return transport.get("/api/v1/schedules?workflow_id=" + workflowId, LIST_TYPE_REF);
  }

  @Override
  public ScheduleDto get(String id) {
    return transport.get("/api/v1/schedules/" + id, ScheduleDto.class);
  }

  @Override
  public boolean delete(String id) {
    transport.delete("/api/v1/schedules/" + id, Void.class);
    return true;
  }
}
