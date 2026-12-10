/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.document.zip;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SafeZipExtractorTest {

  private static final class CollectingHandler implements ZipEntryHandler {
    private final List<String> entryPaths = new ArrayList<>();
    private final List<String> fileNames = new ArrayList<>();
    private final List<byte[]> contents = new ArrayList<>();

    @Override
    public void onEntry(String entryPath, String fileName, byte[] content) {
      entryPaths.add(entryPath);
      fileNames.add(fileName);
      contents.add(content);
    }

    int count() {
      return entryPaths.size();
    }
  }

  private static byte[] buildZip(Map<String, byte[]> entries) throws IOException {
    return buildZip(entries, null);
  }

  private static byte[] buildZip(Map<String, byte[]> entries, String encoding) throws IOException {
    ByteArrayOutputStream bos = new ByteArrayOutputStream();
    try (ZipArchiveOutputStream zos = new ZipArchiveOutputStream(bos)) {
      if (encoding != null) {
        zos.setEncoding(encoding);
      }
      for (Map.Entry<String, byte[]> e : entries.entrySet()) {
        ZipArchiveEntry entry = new ZipArchiveEntry(e.getKey());
        entry.setSize(e.getValue().length);
        zos.putArchiveEntry(entry);
        zos.write(e.getValue());
        zos.closeArchiveEntry();
      }
    }
    return bos.toByteArray();
  }

  private static ZipProperties defaultProperties() {
    return new ZipProperties();
  }

  private static SafeZipExtractor extractor(ZipProperties properties) {
    return new SafeZipExtractor(properties);
  }

  @Test
  @DisplayName(
      "normal multi-file with subdirectories: callbacks in order, entryPath keeps directory prefix, fileName is basename, content matches")
  void extractMultipleFilesWithSubdirectories() throws IOException {
    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("a.txt", "content-a".getBytes(StandardCharsets.UTF_8));
    entries.put("dir/b.docx", "content-b".getBytes(StandardCharsets.UTF_8));
    entries.put("dir/sub/c.pdf", "content-c".getBytes(StandardCharsets.UTF_8));

    CollectingHandler handler = new CollectingHandler();
    extractor(defaultProperties()).extract(new ByteArrayInputStream(buildZip(entries)), handler);

    assertEquals(3, handler.count());
    assertEquals(List.of("a.txt", "dir/b.docx", "dir/sub/c.pdf"), handler.entryPaths);
    assertEquals(List.of("a.txt", "b.docx", "c.pdf"), handler.fileNames);
    assertArrayEquals("content-a".getBytes(StandardCharsets.UTF_8), handler.contents.get(0));
    assertArrayEquals("content-b".getBytes(StandardCharsets.UTF_8), handler.contents.get(1));
    assertArrayEquals("content-c".getBytes(StandardCharsets.UTF_8), handler.contents.get(2));
  }

  @Test
  @DisplayName(
      "zip-slip ../evil.txt → ZipSafetyException(INFRA-4003), handler never receives that entry")
  void rejectZipSlipParentTraversal() throws IOException {
    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("ok.txt", "ok".getBytes(StandardCharsets.UTF_8));
    entries.put("../evil.txt", "evil".getBytes(StandardCharsets.UTF_8));

    CollectingHandler handler = new CollectingHandler();
    ZipSafetyException e =
        assertThrows(
            ZipSafetyException.class,
            () ->
                extractor(defaultProperties())
                    .extract(new ByteArrayInputStream(buildZip(entries)), handler));

    assertEquals("INFRA-4003", e.getErrorCode().code());

    assertEquals(List.of("ok.txt"), handler.entryPaths);
  }

  @Test
  @DisplayName("zip-slip absolute path /etc/passwd → ZipSafetyException(INFRA-4003)")
  void rejectZipSlipAbsolutePath() throws IOException {
    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("/etc/passwd", "root".getBytes(StandardCharsets.UTF_8));

    CollectingHandler handler = new CollectingHandler();
    ZipSafetyException e =
        assertThrows(
            ZipSafetyException.class,
            () ->
                extractor(defaultProperties())
                    .extract(new ByteArrayInputStream(buildZip(entries)), handler));

    assertEquals("INFRA-4003", e.getErrorCode().code());
    assertEquals(0, handler.count());
  }

  @Test
  @DisplayName(
      "zip-slip Windows drive absolute path C:\\windows\\x → ZipSafetyException(INFRA-4003)")
  void rejectZipSlipWindowsDrivePath() throws IOException {
    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("C:\\windows\\x", "x".getBytes(StandardCharsets.UTF_8));

    CollectingHandler handler = new CollectingHandler();
    ZipSafetyException e =
        assertThrows(
            ZipSafetyException.class,
            () ->
                extractor(defaultProperties())
                    .extract(new ByteArrayInputStream(buildZip(entries)), handler));

    assertEquals("INFRA-4003", e.getErrorCode().code());
    assertEquals(0, handler.count());
  }

  @Test
  @DisplayName(
      "entry count exceeded: maxEntries=2, zip with 3 files → ZipSafetyException(INFRA-4004)")
  void rejectTooManyEntries() throws IOException {
    ZipProperties properties = defaultProperties();
    properties.setMaxEntries(2);

    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("a.txt", "a".getBytes(StandardCharsets.UTF_8));
    entries.put("b.txt", "b".getBytes(StandardCharsets.UTF_8));
    entries.put("c.txt", "c".getBytes(StandardCharsets.UTF_8));

    CollectingHandler handler = new CollectingHandler();
    ZipSafetyException e =
        assertThrows(
            ZipSafetyException.class,
            () ->
                extractor(properties)
                    .extract(new ByteArrayInputStream(buildZip(entries)), handler));

    assertEquals("INFRA-4004", e.getErrorCode().code());

    assertEquals(List.of("a.txt", "b.txt"), handler.entryPaths);
  }

  @Test
  @DisplayName(
      "total extracted size exceeded stops immediately: maxTotalSizeMb=0, cumulative overflow → INFRA-4004, later entries not called back")
  void rejectTotalSizeExceededAndStop() throws IOException {
    ZipProperties properties = defaultProperties();

    properties.setMaxTotalSizeMb(0L);

    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("first.txt", "some bytes".getBytes(StandardCharsets.UTF_8));
    entries.put("second.txt", "more bytes".getBytes(StandardCharsets.UTF_8));

    CollectingHandler handler = new CollectingHandler();
    ZipSafetyException e =
        assertThrows(
            ZipSafetyException.class,
            () ->
                extractor(properties)
                    .extract(new ByteArrayInputStream(buildZip(entries)), handler));

    assertEquals("INFRA-4004", e.getErrorCode().code());

    assertEquals(0, handler.count());
  }

  @Test
  @DisplayName(
      "large file pass-through: single-file content format is validated by the caller, this class passes content through as-is")
  void passThroughLargeFileContent() throws IOException {
    byte[] large = new byte[256 * 1024];
    for (int i = 0; i < large.length; i++) {
      large[i] = (byte) (i % 251);
    }
    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("big.bin", large);

    CollectingHandler handler = new CollectingHandler();
    extractor(defaultProperties()).extract(new ByteArrayInputStream(buildZip(entries)), handler);

    assertEquals(1, handler.count());
    assertEquals("big.bin", handler.fileNames.get(0));
    assertArrayEquals(large, handler.contents.get(0));
  }

  @Test
  @DisplayName(
      "directory depth exceeded: maxDepth=2, entry a/b/c/d.txt (depth 3) → ZipSafetyException(INFRA-4004)")
  void rejectTooDeepDirectory() throws IOException {
    ZipProperties properties = defaultProperties();
    properties.setMaxDepth(2);

    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("a/b/c/d.txt", "deep".getBytes(StandardCharsets.UTF_8));

    CollectingHandler handler = new CollectingHandler();
    ZipSafetyException e =
        assertThrows(
            ZipSafetyException.class,
            () ->
                extractor(properties)
                    .extract(new ByteArrayInputStream(buildZip(entries)), handler));

    assertEquals("INFRA-4004", e.getErrorCode().code());
    assertEquals(0, handler.count());
  }

  @Test
  @DisplayName("directory depth boundary: maxDepth=2, entry a/b/c.txt (depth 2) → normal callback")
  void acceptDirectoryDepthAtLimit() throws IOException {
    ZipProperties properties = defaultProperties();
    properties.setMaxDepth(2);

    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("a/b/c.txt", "ok".getBytes(StandardCharsets.UTF_8));

    CollectingHandler handler = new CollectingHandler();
    extractor(properties).extract(new ByteArrayInputStream(buildZip(entries)), handler);

    assertEquals(1, handler.count());
    assertEquals("a/b/c.txt", handler.entryPaths.get(0));
    assertEquals("c.txt", handler.fileNames.get(0));
  }

  @Test
  @DisplayName(
      "GBK file name: writer encodes entry name in GBK (UTF-8 flag not set), reader falls back to GBK decoding and gets the correct Chinese name")
  void decodeGbkFileName() throws IOException {
    String chineseName = "报表.docx";
    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put(chineseName, "data".getBytes(StandardCharsets.UTF_8));

    CollectingHandler handler = new CollectingHandler();
    extractor(defaultProperties())
        .extract(new ByteArrayInputStream(buildZip(entries, "GBK")), handler);

    assertEquals(1, handler.count());
    assertEquals(chineseName, handler.fileNames.get(0));
    assertEquals(chineseName, handler.entryPaths.get(0));
  }

  @Test
  @DisplayName(
      "directory entries skipped: entries ending with dir/ are not called back, only files inside are")
  void skipDirectoryEntries() throws IOException {
    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("dir/", new byte[0]);
    entries.put("dir/file.txt", "f".getBytes(StandardCharsets.UTF_8));

    CollectingHandler handler = new CollectingHandler();
    extractor(defaultProperties()).extract(new ByteArrayInputStream(buildZip(entries)), handler);

    assertEquals(1, handler.count());
    assertEquals("dir/file.txt", handler.entryPaths.get(0));
  }

  @Test
  @DisplayName("empty zip: no entries → returns normally, zero callbacks")
  void extractEmptyZip() throws IOException {
    CollectingHandler handler = new CollectingHandler();
    extractor(defaultProperties())
        .extract(new ByteArrayInputStream(buildZip(new LinkedHashMap<>())), handler);

    assertEquals(0, handler.count());
  }

  @Test
  @DisplayName(
      "non-zip stream: byte[]{1,2,3} → ZipSafetyException(INFRA-4003 unrecognized archive)")
  void rejectNonZipStream() {
    CollectingHandler handler = new CollectingHandler();
    ZipSafetyException e =
        assertThrows(
            ZipSafetyException.class,
            () ->
                extractor(defaultProperties())
                    .extract(new ByteArrayInputStream(new byte[] {1, 2, 3}), handler));

    assertEquals("INFRA-4003", e.getErrorCode().code());
    assertEquals(0, handler.count());
  }

  @Test
  @DisplayName(
      "non-zip signature: ≥4-byte garbage stream (JSON starting with {) → ZipSafetyException(INFRA-4003 unrecognized archive)")
  void rejectNonZipSignature() {

    byte[] jsonGarbage = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);

    CollectingHandler handler = new CollectingHandler();
    ZipSafetyException e =
        assertThrows(
            ZipSafetyException.class,
            () ->
                extractor(defaultProperties())
                    .extract(new ByteArrayInputStream(jsonGarbage), handler));

    assertEquals("INFRA-4003", e.getErrorCode().code());
    assertEquals(0, handler.count());
  }

  @Test
  @DisplayName("entryPath normalization: backslash \\ normalized to forward slash /")
  void normalizeBackslashToForwardSlash() throws IOException {
    Map<String, byte[]> entries = new LinkedHashMap<>();
    entries.put("dir\\sub\\file.txt", "x".getBytes(StandardCharsets.UTF_8));

    CollectingHandler handler = new CollectingHandler();
    extractor(defaultProperties()).extract(new ByteArrayInputStream(buildZip(entries)), handler);

    assertEquals(1, handler.count());
    assertEquals("dir/sub/file.txt", handler.entryPaths.get(0));
    assertEquals("file.txt", handler.fileNames.get(0));
    assertTrue(handler.entryPaths.get(0).indexOf('\\') < 0);
  }
}
