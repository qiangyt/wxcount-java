/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.easydoc;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("EasyDocClient static utility methods")
class EasyDocClientUtilsTest {

  @Nested
  @DisplayName("classifyHttpError: HTTP status -> transient/permanent classification (D10)")
  class ClassifyHttpError {

    @Test
    @DisplayName("401 -> permanent (api-key expired, retry is pointless)")
    void classify_401_permanent() {
      EasyDocException e = EasyDocClient.classifyHttpError("submit", 401, "unauthorized");

      assertInstanceOf(EasyDocPermanentException.class, e);
      assertTrue(e.isPermanent(), "401 should be classified as permanent");
      assertTrue(
          e.getMessage().contains("EasyDoc submit HTTP 401"),
          "msg should contain op + status: " + e.getMessage());
      assertTrue(
          e.getMessage().contains("unauthorized"), "msg should contain body: " + e.getMessage());
    }

    @Test
    @DisplayName("400 -> permanent (bad params/unsupported format)")
    void classify_400_permanent() {
      EasyDocException e = EasyDocClient.classifyHttpError("poll", 400, "bad mode=foo");

      assertInstanceOf(EasyDocPermanentException.class, e);
      assertTrue(e.isPermanent());
      assertTrue(e.getMessage().contains("EasyDoc poll HTTP 400"));
    }

    @Test
    @DisplayName("429 -> transient (rate limited, retryable)")
    void classify_429_transient() {
      EasyDocException e = EasyDocClient.classifyHttpError("submit", 429, "rate limited");

      assertFalse(
          e instanceof EasyDocPermanentException,
          "429 should not be a permanent exception subclass");
      assertFalse(e.isPermanent());
      assertTrue(e.getMessage().contains("EasyDoc submit HTTP 429"));
    }

    @Test
    @DisplayName("5xx (500/502/503/504) -> transient (server-side failure, retryable)")
    void classify_5xx_transient() {
      for (int status : new int[] {500, 502, 503, 504}) {
        EasyDocException e = EasyDocClient.classifyHttpError("submit", status, "upstream");
        assertFalse(
            e instanceof EasyDocPermanentException,
            status + " should not be a permanent exception subclass");
        assertFalse(e.isPermanent(), status + " should be classified as transient");
      }
    }

    @Test
    @DisplayName(
        "other 4xx (403/404/408) -> transient (conservative retry, not in the 401/400 permanent bucket)")
    void classify_other4xx_transient() {
      for (int status : new int[] {403, 404, 408}) {
        EasyDocException e = EasyDocClient.classifyHttpError("submit", status, "client err");
        assertFalse(
            e instanceof EasyDocPermanentException,
            status + " should not be blindly upgraded to permanent");
        assertFalse(
            e.isPermanent(), status + " should fall in the transient bucket (conservative retry)");
      }
    }

    @Test
    @DisplayName("body=null/empty: msg does not blow up (contains only op + status, no NPE/IOOBE)")
    void classify_emptyOrNullBody() {
      EasyDocException empty = EasyDocClient.classifyHttpError("submit", 500, "");
      assertTrue(empty.getMessage().contains("EasyDoc submit HTTP 500"));

      EasyDocException nullBody = EasyDocClient.classifyHttpError("submit", 500, null);
      assertTrue(nullBody.getMessage().contains("EasyDoc submit HTTP 500"));
    }
  }

  @Nested
  @DisplayName(
      "readBody: read success response body (no truncation allowed -- real EasyDoc results can reach ~161 KiB)")
  class ReadBody {

    @Test
    @DisplayName("entity==null -> returns empty string (no NPE)")
    void readBody_nullEntity() throws IOException {
      assertEquals("", EasyDocClient.readBody(null));
    }

    @Test
    @DisplayName("plain short body -> returned as-is")
    void readBody_short() throws IOException {
      StringEntity entity = new StringEntity("ok", StandardCharsets.UTF_8);

      assertEquals("ok", EasyDocClient.readBody(entity));
    }

    @Test
    @DisplayName(
        "165 KiB large body -> fully read out (guard against C1 regression: old impl truncated at 8 KiB and broke the JSON)")
    void readBody_large() throws IOException {
      String sample = readResource("/parse/easydoc-sample-output.json");
      assertTrue(
          sample.length() > 8 * 1024,
          "sample must be > 8 KiB to expose the truncation defect, actual=" + sample.length());

      ByteArrayEntity entity =
          new ByteArrayEntity(
              sample.getBytes(StandardCharsets.UTF_8), ContentType.APPLICATION_OCTET_STREAM);

      String out = EasyDocClient.readBody(entity);
      assertEquals(sample.length(), out.length(), "fully read out, byte length matches");
      assertEquals(sample, out, "full bytes equal (guard against truncation garbling)");
    }

    @Test
    @DisplayName(
        "reading an already-consumed StringEntity -> does not throw (concrete return value depends on httpclient5 stream semantics)")
    void readBody_consumedDoesNotThrow() throws IOException {
      StringEntity entity = new StringEntity("once", StandardCharsets.UTF_8);

      String first = EasyDocClient.readBody(entity);
      assertEquals("once", first, "first read is normal");

      assertDoesNotThrow(() -> EasyDocClient.readBody(entity));
    }
  }

  @Nested
  @DisplayName(
      "readErrorBody: read error response body (truncate at 8 KiB to keep large error bodies from bloating logs)")
  class ReadErrorBody {

    @Test
    @DisplayName("entity==null -> returns empty string (no NPE)")
    void readErrorBody_nullEntity() throws IOException {
      assertEquals("", EasyDocClient.readErrorBody(null));
    }

    @Test
    @DisplayName("small body (< 8 KiB) -> read out as-is")
    void readErrorBody_small() throws IOException {
      StringEntity entity = new StringEntity("{\"error\":\"x\"}", StandardCharsets.UTF_8);

      assertEquals("{\"error\":\"x\"}", EasyDocClient.readErrorBody(entity));
    }

    @Test
    @DisplayName("large body (> 8 KiB) -> truncated to 8 KiB (8192 bytes)")
    void readErrorBody_truncatedAt8KB() throws IOException {
      int total = 10 * 1024;
      StringBuilder sb = new StringBuilder(total);
      for (int i = 0; i < total; i++) {
        sb.append('a');
      }
      ByteArrayEntity entity =
          new ByteArrayEntity(
              sb.toString().getBytes(StandardCharsets.UTF_8), ContentType.APPLICATION_OCTET_STREAM);

      String out = EasyDocClient.readErrorBody(entity);
      assertEquals(8 * 1024, out.length(), "should be truncated to exactly 8 KiB");
    }

    @Test
    @DisplayName("exactly 8 KiB -> not truncated (boundary value)")
    void readErrorBody_exactBoundary() throws IOException {
      byte[] bytes = new byte[8 * 1024];
      java.util.Arrays.fill(bytes, (byte) 'b');
      ByteArrayEntity entity = new ByteArrayEntity(bytes, ContentType.APPLICATION_OCTET_STREAM);

      String out = EasyDocClient.readErrorBody(entity);
      assertEquals(8 * 1024, out.length(), "boundary value: not truncated at exactly 8 KiB");
    }
  }

  @Nested
  @DisplayName(
      "truncate: truncate error message to 200 chars (keep large bodies from bloating logs)")
  class Truncate {

    @Test
    @DisplayName("null -> empty string (no NPE)")
    void truncate_null() {
      assertEquals("", EasyDocClient.truncate(null));
    }

    @Test
    @DisplayName("empty string -> empty string")
    void truncate_empty() {
      assertEquals("", EasyDocClient.truncate(""));
    }

    @Test
    @DisplayName("length < 200 -> returned as-is")
    void truncate_underLimit() {
      String body = "x".repeat(199);

      assertEquals(body, EasyDocClient.truncate(body));
    }

    @Test
    @DisplayName("exactly 200 chars -> returned as-is (boundary value, not truncated)")
    void truncate_exactBoundary() {
      String body = "y".repeat(200);

      assertEquals(body, EasyDocClient.truncate(body));
    }

    @Test
    @DisplayName("length > 200 -> truncated to 200 chars + \"...[truncated]\" suffix")
    void truncate_overLimit() {
      String body = "z".repeat(250);
      String out = EasyDocClient.truncate(body);

      assertEquals(
          200 + "...[truncated]".length(), out.length(), "after truncation = 200 + 13-char suffix");
      assertTrue(out.startsWith("z".repeat(200)), "first 200 chars = original first 200 chars");
      assertTrue(out.endsWith("...[truncated]"), "should carry ...[truncated] suffix");
    }
  }

  private static String readResource(String path) throws IOException {
    try (InputStream in = EasyDocClientUtilsTest.class.getResourceAsStream(path)) {
      if (in == null) {
        throw new IllegalStateException("test resource not found: " + path);
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
