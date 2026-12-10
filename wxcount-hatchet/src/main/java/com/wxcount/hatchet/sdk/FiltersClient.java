/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.List;

public interface FiltersClient {

  List<FilterDto> list();

  List<FilterDto> list(String workflowId);

  FilterDto get(String id);

  FilterDto create(FilterCreateOpts opts);

  boolean delete(String id);

  FilterDto update(String id, FilterUpdateOpts opts);
}
