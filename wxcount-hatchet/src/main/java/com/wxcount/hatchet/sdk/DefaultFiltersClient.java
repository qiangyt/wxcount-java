/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;
import tools.jackson.core.type.TypeReference;

public final class DefaultFiltersClient implements FiltersClient {

  private static final TypeReference<List<FilterDto>> LIST_TYPE_REF = new TypeReference<>() {};

  private final HatchetRestTransport transport;

  public DefaultFiltersClient(HatchetRestTransport transport) {
    this.transport = transport;
  }

  @Override
  public List<FilterDto> list() {
    return transport.get("/api/v1/filters", LIST_TYPE_REF);
  }

  @Override
  public List<FilterDto> list(String workflowId) {
    return transport.get("/api/v1/filters?workflow_id=" + workflowId, LIST_TYPE_REF);
  }

  @Override
  public FilterDto get(String id) {
    return transport.get("/api/v1/filters/" + id, FilterDto.class);
  }

  @Override
  public FilterDto create(FilterCreateOpts opts) {
    return transport.post("/api/v1/filters", opts, FilterDto.class);
  }

  @Override
  public boolean delete(String id) {
    transport.delete("/api/v1/filters/" + id, Void.class);
    return true;
  }

  @Override
  public FilterDto update(FilterUpdateOpts opts) {
    return transport.put("/api/v1/filters/" + opts.id(), opts, FilterDto.class);
  }
}
