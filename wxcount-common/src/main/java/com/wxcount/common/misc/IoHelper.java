/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

public final class IoHelper {

  private IoHelper() {}

  public static String getFileExtension(File file) {
    return getFileExtension(file.getName());
  }

  public static String getFileExtension(String fileName) {
    int dotIndex = fileName.lastIndexOf('.');
    return (dotIndex == -1) ? "" : fileName.substring(dotIndex + 1);
  }

  public static byte[] readFully(InputStream inputStream) {
    try (BufferedInputStream input = new BufferedInputStream(inputStream)) {
      ByteArrayOutputStream output = new ByteArrayOutputStream(1024);
      byte[] buffer = new byte[1024];
      while (true) {
        int read = input.read(buffer);
        if (read == -1) {
          break;
        }
        output.write(buffer, 0, read);
      }
      return output.toByteArray();
    } catch (IOException e) {
      throw new SystemException(SystemErrorCode.INTERNAL_ERROR, "Failed to read input stream", e);
    }
  }
}
