/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.zip;

import java.io.IOException;

@FunctionalInterface
public interface ZipEntryHandler {

  void onEntry(String entryPath, String fileName, byte[] content) throws IOException;
}
