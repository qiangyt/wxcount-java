/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import jakarta.annotation.Nonnull;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Pattern;
import org.apache.commons.codec.DecoderException;
import org.apache.commons.codec.binary.Hex;

public final class Codec {

  private Codec() {}

  @Nonnull
  @SuppressWarnings("null")
  public static final Base64.Encoder KEY_ENCODER =
      Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII));

  @Nonnull
  @SuppressWarnings("null")
  public static final Pattern BASE64URL_PATTERN = Pattern.compile("[0-9A-Za-z_-]*");

  @Nonnull
  @SuppressWarnings("null")
  public static final Base64.Encoder BASE64_URL_ENCODER = Base64.getUrlEncoder().withoutPadding();

  @Nonnull
  @SuppressWarnings("null")
  public static final Base64.Decoder BASE64_URL_DECODER = Base64.getUrlDecoder();

  public static byte[] decodeHex(String hex) {
    if (hex == null) {
      return new byte[0];
    }
    try {
      return Hex.decodeHex(hex);
    } catch (DecoderException e) {
      throw new SystemException(SystemErrorCode.INTERNAL_ERROR, "Invalid hex string: " + hex, e);
    }
  }

  public static String encodeHex(byte[] bytes) {
    if (bytes == null) {
      return "";
    }
    return Hex.encodeHexString(bytes);
  }

  public static String bytesToBase64(byte[] bytes) {
    if (bytes == null) {
      return "";
    }
    return BASE64_URL_ENCODER.encodeToString(bytes);
  }

  public static byte[] base64ToBytes(String base64ed) {
    if (base64ed == null) {
      return new byte[0];
    }
    return BASE64_URL_DECODER.decode(base64ed);
  }

  public static boolean isValidBase64Url(String base64) {
    return base64 != null && BASE64URL_PATTERN.matcher(base64).matches();
  }

  static void longTobytes(long value, @Nonnull byte[] bytes, int offset) {
    if (bytes.length < offset + 8) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR,
          "bytes length is too short: " + bytes.length + " < " + (offset + 8));
    }
    for (int j = 0; j < 8; j++) {
      int idx = offset + j;
      bytes[idx] = (byte) ((value >> (8 * (7 - j))) & 0xFF);
    }
  }

  static long bytesTolong(@Nonnull byte[] bytes, int offset) {
    if (bytes.length < offset + 8) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR,
          "bytes length is too short: " + bytes.length + " < " + (offset + 8));
    }

    long value = 0;
    for (int j = 0; j < 8; j++) {
      int idx = offset + j;
      value |= (bytes[idx] & 0xFFL) << (8 * (7 - j));
    }
    return value;
  }
}
