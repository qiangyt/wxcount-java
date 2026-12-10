/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.easydoc;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("EasyDocClient call logging")
class EasyDocClientLogTest {

  private EasyDocClientSubmitTest.FakeHttpClient httpClient;
  private EasyDocClient client;
  private Logger logger;
  private ListAppender<ILoggingEvent> appender;

  @BeforeEach
  void setUp() {
    httpClient = new EasyDocClientSubmitTest.FakeHttpClient();
    EasyDocProperties props = new EasyDocProperties();
    props.setBaseUrl("https://api.easylink-ai.com");
    props.setApiKey("test-api-key");
    props.setParseMode("pro");
    client = new EasyDocClient(httpClient, props);

    logger = (Logger) LoggerFactory.getLogger(EasyDocClient.class);
    appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
  }

  @AfterEach
  void tearDown() {
    logger.detachAppender(appender);
  }

  @Test
  @DisplayName("submit success: info log has inputs file/bytes/mode + output taskId + took ms")
  void submit_success_logsInfo() {
    httpClient.setResponse(200, "{\"success\":true,\"data\":{\"task_id\":\"task-xyz\"}}");
    byte[] pdf = "%PDF-1.4 fake".getBytes(StandardCharsets.UTF_8);

    client.submit(pdf, "env_cookbook.pdf", "pro");

    ILoggingEvent info = findByLevel(Level.INFO);
    String msg = info.getFormattedMessage();
    assertTrue(msg.contains("[easydoc] submit"), "should have [easydoc] submit prefix: " + msg);
    assertTrue(msg.contains("file=env_cookbook.pdf"), "input fileName: " + msg);
    assertTrue(msg.contains("bytes=" + pdf.length), "input byte count: " + msg);
    assertTrue(msg.contains("mode=pro"), "input mode: " + msg);
    assertTrue(msg.contains("taskId=task-xyz"), "output taskId: " + msg);
    assertTrue(msg.contains("took="), "took: " + msg);
  }

  @Test
  @DisplayName("submit 401: warn log has permanent=true and reason (HTTP status)")
  void submit_401_logsWarn() {
    httpClient.setResponse(401, "{\"success\":false,\"error\":\"unauthorized\"}");
    byte[] pdf = "x".getBytes(StandardCharsets.UTF_8);

    assertThrows(EasyDocPermanentException.class, () -> client.submit(pdf, "a.pdf", "pro"));

    ILoggingEvent warn = findByLevel(Level.WARN);
    String msg = warn.getFormattedMessage();
    assertTrue(msg.contains("[easydoc] submit"), "should have [easydoc] submit prefix: " + msg);
    assertTrue(
        msg.contains("permanent=true"),
        "warn should contain classification permanent=true: " + msg);
    assertTrue(msg.contains("401"), "warn should contain HTTP status 401: " + msg);
  }

  @Test
  @DisplayName("poll success: info log has input taskId + output status + took ms")
  void poll_success_logsInfo() {
    httpClient.setResponse(
        200, "{\"success\":true,\"data\":{\"task_id\":\"t1\",\"status\":\"PROCESSING\"}}");

    client.poll("t1");

    ILoggingEvent info = findByLevel(Level.INFO);
    String msg = info.getFormattedMessage();
    assertTrue(msg.contains("[easydoc] poll"), "should have [easydoc] poll prefix: " + msg);
    assertTrue(msg.contains("taskId=t1"), "input taskId: " + msg);
    assertTrue(msg.contains("status=PROCESSING"), "output status: " + msg);
    assertTrue(msg.contains("took="), "took: " + msg);
  }

  private ILoggingEvent findByLevel(Level level) {
    return appender.list.stream()
        .filter(e -> e.getLevel() == level)
        .findFirst()
        .orElseThrow(
            () -> new AssertionError("no " + level + " log captured, captured: " + appender.list));
  }
}
