/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.rest;

import com.wxcount.common.exception.BaseException;

public interface RemoteErrorMapper {

  BaseException map(int status, String body, String reqUri);
}
