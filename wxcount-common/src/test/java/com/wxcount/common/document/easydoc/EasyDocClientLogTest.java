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

@DisplayName("EasyDocClient 调用日志")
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
  @DisplayName("submit 成功：info 日志含入参 file/bytes/mode + 出参 taskId + 耗时 ms")
  void submit_success_logsInfo() {
    httpClient.setResponse(200, "{\"success\":true,\"data\":{\"task_id\":\"task-xyz\"}}");
    byte[] pdf = "%PDF-1.4 fake".getBytes(StandardCharsets.UTF_8);

    client.submit(pdf, "env_cookbook.pdf", "pro");

    ILoggingEvent info = findByLevel(Level.INFO);
    String msg = info.getFormattedMessage();
    assertTrue(msg.contains("[easydoc] submit"), "应带 [easydoc] submit 前缀: " + msg);
    assertTrue(msg.contains("file=env_cookbook.pdf"), "入参 fileName: " + msg);
    assertTrue(msg.contains("bytes=" + pdf.length), "入参字节数: " + msg);
    assertTrue(msg.contains("mode=pro"), "入参 mode: " + msg);
    assertTrue(msg.contains("taskId=task-xyz"), "出参 taskId: " + msg);
    assertTrue(msg.contains("took="), "耗时: " + msg);
  }

  @Test
  @DisplayName("submit 401：warn 日志含 permanent=true 与原因（HTTP 状态）")
  void submit_401_logsWarn() {
    httpClient.setResponse(401, "{\"success\":false,\"error\":\"unauthorized\"}");
    byte[] pdf = "x".getBytes(StandardCharsets.UTF_8);

    assertThrows(EasyDocPermanentException.class, () -> client.submit(pdf, "a.pdf", "pro"));

    ILoggingEvent warn = findByLevel(Level.WARN);
    String msg = warn.getFormattedMessage();
    assertTrue(msg.contains("[easydoc] submit"), "应带 [easydoc] submit 前缀: " + msg);
    assertTrue(msg.contains("permanent=true"), "warn 应含分类 permanent=true: " + msg);
    assertTrue(msg.contains("401"), "warn 应含 HTTP 状态码 401: " + msg);
  }

  @Test
  @DisplayName("poll 成功：info 日志含入参 taskId + 出参 status + 耗时 ms")
  void poll_success_logsInfo() {
    httpClient.setResponse(
        200, "{\"success\":true,\"data\":{\"task_id\":\"t1\",\"status\":\"PROCESSING\"}}");

    client.poll("t1");

    ILoggingEvent info = findByLevel(Level.INFO);
    String msg = info.getFormattedMessage();
    assertTrue(msg.contains("[easydoc] poll"), "应带 [easydoc] poll 前缀: " + msg);
    assertTrue(msg.contains("taskId=t1"), "入参 taskId: " + msg);
    assertTrue(msg.contains("status=PROCESSING"), "出参 status: " + msg);
    assertTrue(msg.contains("took="), "耗时: " + msg);
  }

  private ILoggingEvent findByLevel(Level level) {
    return appender.list.stream()
        .filter(e -> e.getLevel() == level)
        .findFirst()
        .orElseThrow(() -> new AssertionError("未捕获到 " + level + " 日志，已捕获: " + appender.list));
  }
}
