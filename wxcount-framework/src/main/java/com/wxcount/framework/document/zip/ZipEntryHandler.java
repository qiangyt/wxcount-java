package com.wxcount.framework.document.zip;

import java.io.IOException;

@FunctionalInterface
public interface ZipEntryHandler {

  void onEntry(String entryPath, String fileName, byte[] content) throws IOException;
}
