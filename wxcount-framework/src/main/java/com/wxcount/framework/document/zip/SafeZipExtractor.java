/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.zip;

import com.wxcount.framework.infra.InfraErrorCode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;

public class SafeZipExtractor {

  private static final String FALLBACK_CHARSET = "GBK";

  private static final int READ_BUFFER_SIZE = 8192;

  private static final int SIG_LOCAL_FILE_HEADER = 0x504B0304;

  private static final int SIG_END_OF_CENTRAL_DIRECTORY = 0x504B0506;

  private static final int SIGNATURE_LENGTH = 4;

  private final ZipProperties properties;

  public SafeZipExtractor(ZipProperties properties) {
    this.properties = properties;
  }

  public void extract(InputStream zipStream, ZipEntryHandler handler) {
    int entryCount = 0;
    long totalUncompressed = 0L;
    long maxTotalBytes = properties.getMaxTotalSizeMb() * 1024 * 1024;
    try (PushbackInputStream pushback = new PushbackInputStream(zipStream, SIGNATURE_LENGTH)) {
      checkZipSignature(pushback);
      try (ZipArchiveInputStream zis = new ZipArchiveInputStream(pushback, FALLBACK_CHARSET)) {
        ZipArchiveEntry entry = zis.getNextEntry();
        while (entry != null) {
          if (entry.isDirectory()) {
            entry = zis.getNextEntry();
            continue;
          }
          String rawName = entry.getName();
          String normalized = rawName.replace('\\', '/');
          checkZipSlip(normalized, rawName);
          entryCount++;
          if (entryCount > properties.getMaxEntries()) {
            throw new ZipSafetyException(
                InfraErrorCode.ZIP_LIMIT_EXCEEDED,
                new Object[] {"entries > " + properties.getMaxEntries()});
          }
          checkDepth(normalized);

          byte[] content = readBounded(zis, maxTotalBytes - totalUncompressed);
          totalUncompressed += content.length;
          String fileName = normalized.substring(normalized.lastIndexOf('/') + 1);
          handler.onEntry(normalized, fileName, content);
          entry = zis.getNextEntry();
        }
      }
    } catch (IOException e) {
      throw new ZipSafetyException(
          InfraErrorCode.ZIP_UNSAFE_ENTRY,
          new Object[] {"unreadable archive: " + e.getMessage()},
          e);
    }
  }

  private static void checkZipSignature(PushbackInputStream pushback) throws IOException {
    byte[] head = new byte[SIGNATURE_LENGTH];
    int read = 0;
    while (read < SIGNATURE_LENGTH) {
      int n = pushback.read(head, read, SIGNATURE_LENGTH - read);
      if (n == -1) {
        break;
      }
      read += n;
    }
    if (read > 0) {
      pushback.unread(head, 0, read);
    }
    if (read < SIGNATURE_LENGTH) {
      throw new ZipSafetyException(
          InfraErrorCode.ZIP_UNSAFE_ENTRY, new Object[] {"unreadable archive: too short"});
    }
    int signature =
        ((head[0] & 0xFF) << 24)
            | ((head[1] & 0xFF) << 16)
            | ((head[2] & 0xFF) << 8)
            | (head[3] & 0xFF);
    if (signature != SIG_LOCAL_FILE_HEADER && signature != SIG_END_OF_CENTRAL_DIRECTORY) {
      throw new ZipSafetyException(
          InfraErrorCode.ZIP_UNSAFE_ENTRY, new Object[] {"unreadable archive: not a zip"});
    }
  }

  private static void checkZipSlip(String normalized, String rawName) {
    if (normalized.startsWith("/") || normalized.contains("..") || isWindowsDrivePath(normalized)) {
      throw new ZipSafetyException(InfraErrorCode.ZIP_UNSAFE_ENTRY, new Object[] {rawName});
    }
  }

  private static boolean isWindowsDrivePath(String normalized) {
    return normalized.length() >= 2
        && Character.isLetter(normalized.charAt(0))
        && normalized.charAt(1) == ':';
  }

  private void checkDepth(String normalized) {
    int lastSlash = normalized.lastIndexOf('/');
    if (lastSlash < 0) {
      return;
    }
    int depth = normalized.substring(0, lastSlash).split("/").length;
    if (depth > properties.getMaxDepth()) {
      throw new ZipSafetyException(
          InfraErrorCode.ZIP_LIMIT_EXCEEDED,
          new Object[] {"depth > " + properties.getMaxDepth() + ": " + normalized});
    }
  }

  private static byte[] readBounded(ZipArchiveInputStream zis, long remainingBudget)
      throws IOException {
    ByteArrayOutputStream bos = new ByteArrayOutputStream();
    byte[] buf = new byte[READ_BUFFER_SIZE];
    int n = zis.read(buf);
    while (n != -1) {
      bos.write(buf, 0, n);
      if (bos.size() > remainingBudget) {
        throw new ZipSafetyException(
            InfraErrorCode.ZIP_LIMIT_EXCEEDED, new Object[] {"total uncompressed size exceeded"});
      }
      n = zis.read(buf);
    }
    return bos.toByteArray();
  }
}
