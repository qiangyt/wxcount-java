/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.FilterCreateOpts;
import com.wxcount.hatchet.sdk.FilterDto;
import com.wxcount.hatchet.sdk.FilterListResponse;
import com.wxcount.hatchet.sdk.FilterUpdateOpts;
import com.wxcount.hatchet.sdk.FiltersClient;
import java.util.List;
import tools.jackson.core.type.TypeReference;

public final class DefaultFiltersClient implements FiltersClient {

  private static final TypeReference<FilterListResponse> LIST_TYPE_REF = new TypeReference<>() {};

  private final HatchetRestTransport transport;
  private final String tenantId;

  public DefaultFiltersClient(HatchetRestTransport transport, String tenantId) {
    this.transport = transport;
    this.tenantId = tenantId;
  }

  @Override
  public List<FilterDto> list() {
    requireTenantId();
    FilterListResponse response = transport.get(filtersPath(""), LIST_TYPE_REF);
    return response.rows() == null ? List.of() : response.rows();
  }

  @Override
  public List<FilterDto> list(String workflowId) {
    requireTenantId();

    FilterListResponse response =
        transport.get(
            filtersPath("?workflowIds=" + HatchetRestTransport.encodeQueryParam(workflowId)),
            LIST_TYPE_REF);
    return response.rows() == null ? List.of() : response.rows();
  }

  @Override
  public FilterDto get(String id) {
    requireTenantId();
    return transport.get(
        filtersPath("/" + HatchetRestTransport.encodeQueryParam(id)), FilterDto.class);
  }

  @Override
  public FilterDto create(FilterCreateOpts opts) {
    requireTenantId();
    return transport.post(filtersPath(""), opts, FilterDto.class);
  }

  @Override
  public boolean delete(String id) {
    requireTenantId();
    transport.delete(filtersPath("/" + HatchetRestTransport.encodeQueryParam(id)), Void.class);
    return true;
  }

  @Override
  public FilterDto update(String id, FilterUpdateOpts opts) {
    requireTenantId();

    return transport.patch(
        filtersPath("/" + HatchetRestTransport.encodeQueryParam(id)), opts, FilterDto.class);
  }

  private String filtersPath(String suffix) {
    return "/api/v1/stable/tenants/"
        + HatchetRestTransport.encodeQueryParam(tenantId)
        + "/filters"
        + suffix;
  }

  private void requireTenantId() {
    HatchetRestTransport.requireTenantId(tenantId, "filters client");
  }
}
