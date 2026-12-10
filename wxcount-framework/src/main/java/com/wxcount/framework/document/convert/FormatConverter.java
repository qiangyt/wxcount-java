/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.convert;

public interface FormatConverter {

  byte[] convertToPdf(byte[] source, String filename);
}
