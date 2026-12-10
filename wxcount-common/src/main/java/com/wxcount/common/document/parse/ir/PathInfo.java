/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse.ir;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record PathInfo(
    @JsonProperty("path_context") String pathContext, @JsonProperty("path") List<PathEntry> path) {}
