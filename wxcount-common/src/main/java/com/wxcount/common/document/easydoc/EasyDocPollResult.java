/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.easydoc;

import tools.jackson.databind.JsonNode;

public record EasyDocPollResult(String status, JsonNode results) {}
