/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.document.zip;

import java.io.IOException;

@FunctionalInterface
public interface ZipEntryHandler {

  void onEntry(String entryPath, String fileName, byte[] content) throws IOException;
}
