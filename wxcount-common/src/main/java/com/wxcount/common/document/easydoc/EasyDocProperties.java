/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.easydoc;

@lombok.Getter
@lombok.Setter
public class EasyDocProperties implements EasyDocConstants {

  private String baseUrl = DEFAULT_BASE_URL;

  private String apiKey;

  private String parseMode = DEFAULT_PARSE_MODE;

  private int timeoutSeconds = DEFAULT_TOTAL_TIMEOUT_SECONDS;
}
