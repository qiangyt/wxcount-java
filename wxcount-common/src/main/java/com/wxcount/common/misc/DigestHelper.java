/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.util.zip.CRC32;
import org.apache.commons.codec.digest.DigestUtils;

public final class DigestHelper {

  private DigestHelper() {}

  public static byte[] sha256(BufferedInputStream ins) {
    try {
      ins.mark(Integer.MAX_VALUE);

      byte[] digest = DigestUtils.sha256(ins);
      ins.reset();

      return digest;
    } catch (IOException e) {
      throw new SystemException(SystemErrorCode.INTERNAL_ERROR, "Failed to calculate SHA256", e);
    }
  }

  public static int[] crc32(BufferedInputStream ins) {
    try {
      ins.mark(Integer.MAX_VALUE);

      CRC32 crc = new CRC32();
      byte[] buf = new byte[8192];
      int got;
      int total = 0;
      while (true) {
        got = ins.read(buf);
        if (got == -1) {
          break;
        }
        total += got;
        crc.update(buf, 0, got);
      }
      ins.reset();

      return new int[] {(int) crc.getValue(), total};
    } catch (IOException e) {
      throw new SystemException(SystemErrorCode.INTERNAL_ERROR, "Failed to calculate CRC32", e);
    }
  }
}
