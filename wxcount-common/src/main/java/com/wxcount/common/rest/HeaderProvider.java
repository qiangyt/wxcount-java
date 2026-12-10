/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.rest;

import java.util.Map;

public interface HeaderProvider {

  Map<String, String> headers();

  HeaderProvider withBearerToken(String token);

  HeaderProvider withHeader(String name, String value);
}
