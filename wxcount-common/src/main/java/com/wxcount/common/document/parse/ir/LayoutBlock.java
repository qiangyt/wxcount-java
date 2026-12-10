/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse.ir;

import com.fasterxml.jackson.annotation.JsonProperty;

public record LayoutBlock(
    @JsonProperty("page_number") int pageNumber,
    @JsonProperty("coordinates") double[] coordinates,
    @JsonProperty("system") String system,
    @JsonProperty("layout_width") int layoutWidth,
    @JsonProperty("layout_height") int layoutHeight) {}
