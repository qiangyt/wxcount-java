/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.util.List;
import tools.jackson.core.type.TypeReference;

public final class DefaultCronsClient implements CronsClient {

  private static final TypeReference<List<CronDto>> LIST_TYPE_REF = new TypeReference<>() {};

  private final HatchetRestTransport transport;

  public DefaultCronsClient(HatchetRestTransport transport) {
    this.transport = transport;
  }

  @Override
  public CronDto create(CronCreateOpts opts) {
    return transport.post("/api/v1/crons", opts, CronDto.class);
  }

  @Override
  public List<CronDto> list() {
    return transport.get("/api/v1/crons", LIST_TYPE_REF);
  }

  @Override
  public CronDto get(String id) {
    return transport.get("/api/v1/crons/" + id, CronDto.class);
  }

  @Override
  public boolean delete(String id) {
    transport.delete("/api/v1/crons/" + id, Void.class);
    return true;
  }
}
