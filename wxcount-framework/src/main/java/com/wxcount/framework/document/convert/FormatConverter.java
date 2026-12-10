/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.document.convert;

public interface FormatConverter {

  byte[] convertToPdf(byte[] source, String filename);
}
