package com.wxcount.common.document.easydoc;

import com.wxcount.common.json.JacksonHelper;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("EasyDocParser 错误分类（D10）")
class EasyDocParserErrorTest {

  @Test
  @DisplayName("poll FAILED：服务端判定文件不可解析 → 永久 EasyDocPermanentException")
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
    assertTrue(e.isPermanent(), "服务端 FAILED 应分类为永久错误（文件损坏类，重试无意义）");
  }

  @Test
  @DisplayName("轮询超时：一直 PROCESSING 且总时长超 timeoutSeconds → 瞬时 EasyDocException")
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
    assertTrue(!(e instanceof EasyDocPermanentException) && !e.isPermanent(), "轮询超时应分类为瞬时错误");
  }
}
