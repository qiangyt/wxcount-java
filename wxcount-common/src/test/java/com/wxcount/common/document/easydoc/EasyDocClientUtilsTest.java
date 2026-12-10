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

@DisplayName("EasyDocClient 静态工具方法")
class EasyDocClientUtilsTest {

  @Nested
  @DisplayName("classifyHttpError：HTTP 状态→瞬时/永久分类（D10）")
  class ClassifyHttpError {

    @Test
    @DisplayName("401 → 永久（api-key 失效，重试无意义）")
    void classify_401_permanent() {
      EasyDocException e = EasyDocClient.classifyHttpError("submit", 401, "unauthorized");

      assertInstanceOf(EasyDocPermanentException.class, e);
      assertTrue(e.isPermanent(), "401 应分类为永久");
      assertTrue(
          e.getMessage().contains("EasyDoc submit HTTP 401"),
          "msg 应含 op + status: " + e.getMessage());
      assertTrue(e.getMessage().contains("unauthorized"), "msg 应含 body: " + e.getMessage());
    }

    @Test
    @DisplayName("400 → 永久（参数错/不支持格式）")
    void classify_400_permanent() {
      EasyDocException e = EasyDocClient.classifyHttpError("poll", 400, "bad mode=foo");

      assertInstanceOf(EasyDocPermanentException.class, e);
      assertTrue(e.isPermanent());
      assertTrue(e.getMessage().contains("EasyDoc poll HTTP 400"));
    }

    @Test
    @DisplayName("429 → 瞬时（限流，可重试）")
    void classify_429_transient() {
      EasyDocException e = EasyDocClient.classifyHttpError("submit", 429, "rate limited");

      assertFalse(e instanceof EasyDocPermanentException, "429 不应是永久异常子类");
      assertFalse(e.isPermanent());
      assertTrue(e.getMessage().contains("EasyDoc submit HTTP 429"));
    }

    @Test
    @DisplayName("5xx（500/502/503/504）→ 瞬时（服务端故障，可重试）")
    void classify_5xx_transient() {
      for (int status : new int[] {500, 502, 503, 504}) {
        EasyDocException e = EasyDocClient.classifyHttpError("submit", status, "upstream");
        assertFalse(
            e instanceof EasyDocPermanentException, status + " 不应是永久异常子类");
        assertFalse(e.isPermanent(), status + " 应分类为瞬时");
      }
    }

    @Test
    @DisplayName("其他 4xx（403/404/408）→ 瞬时（保守重试，不属于 401/400 永久档）")
    void classify_other4xx_transient() {
      for (int status : new int[] {403, 404, 408}) {
        EasyDocException e = EasyDocClient.classifyHttpError("submit", status, "client err");
        assertFalse(
            e instanceof EasyDocPermanentException, status + " 不应被盲目升级为永久");
        assertFalse(e.isPermanent(), status + " 应走瞬时档（保守重试）");
      }
    }

    @Test
    @DisplayName("body=null/空串时 msg 不崩（仅含 op + status，不 NPE/IOOBE）")
    void classify_emptyOrNullBody() {
      EasyDocException empty = EasyDocClient.classifyHttpError("submit", 500, "");
      assertTrue(empty.getMessage().contains("EasyDoc submit HTTP 500"));

      EasyDocException nullBody = EasyDocClient.classifyHttpError("submit", 500, null);
      assertTrue(nullBody.getMessage().contains("EasyDoc submit HTTP 500"));
    }
  }

  @Nested
  @DisplayName("readBody：读成功响应体（不允许截断——真实 EasyDoc results 可达 ~161 KiB）")
  class ReadBody {

    @Test
    @DisplayName("entity==null → 返回空串（不 NPE）")
    void readBody_nullEntity() throws IOException {
      assertEquals("", EasyDocClient.readBody(null));
    }

    @Test
    @DisplayName("普通短 body → 原样返回")
    void readBody_short() throws IOException {
      StringEntity entity = new StringEntity("ok", StandardCharsets.UTF_8);

      assertEquals("ok", EasyDocClient.readBody(entity));
    }

    @Test
    @DisplayName("165 KiB 大 body → 全量读出（防 C1 回归：旧实现截到 8 KiB 把 JSON 砍坏）")
    void readBody_large() throws IOException {
      String sample = readResource("/parse/easydoc-sample-output.json");
      assertTrue(
          sample.length() > 8 * 1024,
          "样本应 > 8 KiB 才暴露截断缺陷，实际=" + sample.length());

      ByteArrayEntity entity =
          new ByteArrayEntity(sample.getBytes(StandardCharsets.UTF_8), ContentType.APPLICATION_OCTET_STREAM);

      String out = EasyDocClient.readBody(entity);
      assertEquals(sample.length(), out.length(), "全量读出，字节长度一致");
      assertEquals(sample, out, "全量字节相等（防截断乱码）");
    }

    @Test
    @DisplayName("读已读完的 StringEntity → 不抛异常（具体返回值由 httpclient5 流语义决定）")
    void readBody_consumedDoesNotThrow() throws IOException {
      StringEntity entity = new StringEntity("once", StandardCharsets.UTF_8);

      String first = EasyDocClient.readBody(entity);
      assertEquals("once", first, "首次读取正常");

      assertDoesNotThrow(() -> EasyDocClient.readBody(entity));
    }
  }

  @Nested
  @DisplayName("readErrorBody：读错误响应体（截断 8 KiB 防大错误体爆日志）")
  class ReadErrorBody {

    @Test
    @DisplayName("entity==null → 返回空串（不 NPE）")
    void readErrorBody_nullEntity() throws IOException {
      assertEquals("", EasyDocClient.readErrorBody(null));
    }

    @Test
    @DisplayName("小 body（< 8 KiB）→ 原样读出")
    void readErrorBody_small() throws IOException {
      StringEntity entity = new StringEntity("{\"error\":\"x\"}", StandardCharsets.UTF_8);

      assertEquals("{\"error\":\"x\"}", EasyDocClient.readErrorBody(entity));
    }

    @Test
    @DisplayName("大 body（> 8 KiB）→ 截断到 8 KiB（8192 字节）")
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
      assertEquals(8 * 1024, out.length(), "应恰好截断到 8 KiB");
    }

    @Test
    @DisplayName("恰好 8 KiB → 不截断（边界值）")
    void readErrorBody_exactBoundary() throws IOException {
      byte[] bytes = new byte[8 * 1024];
      java.util.Arrays.fill(bytes, (byte) 'b');
      ByteArrayEntity entity = new ByteArrayEntity(bytes, ContentType.APPLICATION_OCTET_STREAM);

      String out = EasyDocClient.readErrorBody(entity);
      assertEquals(8 * 1024, out.length(), "边界值：恰好 8 KiB 时不截断");
    }
  }

  @Nested
  @DisplayName("truncate：错误信息截断到 200 字符（防大 body 撑爆日志）")
  class Truncate {

    @Test
    @DisplayName("null → 空串（不 NPE）")
    void truncate_null() {
      assertEquals("", EasyDocClient.truncate(null));
    }

    @Test
    @DisplayName("空串 → 空串")
    void truncate_empty() {
      assertEquals("", EasyDocClient.truncate(""));
    }

    @Test
    @DisplayName("长度 < 200 → 原样返回")
    void truncate_underLimit() {
      String body = "x".repeat(199);

      assertEquals(body, EasyDocClient.truncate(body));
    }

    @Test
    @DisplayName("恰好 200 字符 → 原样返回（边界值，不截断）")
    void truncate_exactBoundary() {
      String body = "y".repeat(200);

      assertEquals(body, EasyDocClient.truncate(body));
    }

    @Test
    @DisplayName("长度 > 200 → 截到 200 字符 + \"...[truncated]\" 后缀")
    void truncate_overLimit() {
      String body = "z".repeat(250);
      String out = EasyDocClient.truncate(body);

      assertEquals(200 + "...[truncated]".length(), out.length(), "截断后 = 200 + 13 后缀");
      assertTrue(out.startsWith("z".repeat(200)), "前 200 字符 = 原始前 200 字符");
      assertTrue(out.endsWith("...[truncated]"), "应带 ...[truncated] 后缀");
    }
  }

  private static String readResource(String path) throws IOException {
    try (InputStream in = EasyDocClientUtilsTest.class.getResourceAsStream(path)) {
      if (in == null) {
        throw new IllegalStateException("测试资源不存在: " + path);
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
