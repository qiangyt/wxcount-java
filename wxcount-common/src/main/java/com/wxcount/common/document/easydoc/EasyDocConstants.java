/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.easydoc;

@SuppressWarnings({"PMD.ConstantsInInterface", "PMD.UnnecessaryModifier"})
public interface EasyDocConstants {

  public static final String SUBMIT_PATH = "/v1/easydoc/parse";

  public static final String POLL_PATH_PREFIX = "/v1/easydoc/parse/";

  public static final String HEADER_API_KEY = "api-key";

  public static final String DEFAULT_BASE_URL = "https://api.easylink-ai.com";

  public static final String DEFAULT_PARSE_MODE = "pro";

  public static final int DEFAULT_TOTAL_TIMEOUT_SECONDS = 300;

  public static final long DEFAULT_POLL_INTERVAL_MILLIS = 4_000L;
}
