/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.parse.ir;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ImageRef(@JsonProperty("format") String format, @JsonProperty("url") String url) {}
