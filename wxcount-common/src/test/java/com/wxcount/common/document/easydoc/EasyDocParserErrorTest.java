/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.easydoc;

import com.wxcount.common.json.JacksonHelper;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("EasyDocParser error classification (D10)")
class EasyDocParserErrorTest {

  @Test
  @DisplayName(
      "poll FAILED: server-side deems file unparseable -> permanent EasyDocPermanentException")
  void pollFailed_permanent() {
    EasyDocClient failedClient =
        new EasyDocParserTest.FakeEasyDocClient() {
          @Override
          public EasyDocPollResult poll(String taskId) {
            return new EasyDocPollResult("FAILED", null);
          }
        };
    EasyDocProperties props = new EasyDocProperties();
    props.setTimeoutSeconds(300);
    EasyDocParser parser = new EasyDocParser(failedClient, JacksonHelper.DEFAULT, props, 0L);

    EasyDocPermanentException e =
        assertThrows(
            EasyDocPermanentException.class,
            () ->
                parser.parse(
                    new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), "pdf"));
    assertTrue(
        e.isPermanent(),
        "server-side FAILED should be classified as permanent error (file-corruption class, retry is pointless)");
  }

  @Test
  @DisplayName(
      "poll timeout: stays PROCESSING and total duration exceeds timeoutSeconds -> transient EasyDocException")
  void pollTimeout_transient() {
    EasyDocClient processingClient =
        new EasyDocParserTest.FakeEasyDocClient() {
          @Override
          public EasyDocPollResult poll(String taskId) {
            return new EasyDocPollResult("PROCESSING", null);
          }
        };
    EasyDocProperties props = new EasyDocProperties();
    props.setTimeoutSeconds(0);
    EasyDocParser parser = new EasyDocParser(processingClient, JacksonHelper.DEFAULT, props, 0L);

    EasyDocException e =
        assertThrows(
            EasyDocException.class,
            () ->
                parser.parse(
                    new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), "pdf"));
    assertTrue(
        !(e instanceof EasyDocPermanentException) && !e.isPermanent(),
        "poll timeout should be classified as transient error");
  }
}
