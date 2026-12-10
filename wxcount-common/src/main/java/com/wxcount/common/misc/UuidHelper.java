/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import jakarta.annotation.Nonnull;
import java.util.UUID;

public final class UuidHelper {

  private UuidHelper() {}

  @Nonnull
  @SuppressWarnings("null")
  public static String shortUuid() {
    UUID uuid = UUID.randomUUID();
    return compress(uuid);
  }

  public static String compress(UUID uuid) {
    if (uuid == null) {
      return null;
    }

    byte[] byUuid = new byte[16];
    long least = uuid.getLeastSignificantBits();
    long most = uuid.getMostSignificantBits();
    Codec.longTobytes(most, byUuid, 0);
    Codec.longTobytes(least, byUuid, 8);
    return Codec.bytesToBase64(byUuid);
  }

  public static UUID uncompress(String compressedUuid) {
    if (compressedUuid == null) {
      return null;
    }

    if (compressedUuid.length() != 22) {
      throw new SystemException(SystemErrorCode.INTERNAL_ERROR, "Invalid uuid!");
    }

    byte[] byUuid = Codec.base64ToBytes(compressedUuid);
    if (byUuid == null) {
      throw new SystemException(SystemErrorCode.INTERNAL_ERROR, "Invalid uuid!");
    }

    long most = Codec.bytesTolong(byUuid, 0);
    long least = Codec.bytesTolong(byUuid, 8);
    return new UUID(most, least);
  }
}
