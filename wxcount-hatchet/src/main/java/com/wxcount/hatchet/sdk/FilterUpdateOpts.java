/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.Map;

public record FilterUpdateOpts(String expression, String scope, Map<String, Object> payload) {}
