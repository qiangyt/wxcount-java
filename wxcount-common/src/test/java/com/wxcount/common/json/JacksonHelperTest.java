/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.json;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.*;

class JacksonHelperTest {

  private static final TestBean BEAN = new TestBean("test", 456);
  private static final String BEAN_JSON = "{\"name\":\"test\",\"value\":456}";

  @Test
  void testStr() {
    String json = JacksonHelper.str(new TestBean("hello", 123));
    assertNotNull(json);
    assertTrue(json.contains("hello"));
    assertTrue(json.contains("123"));
  }

  @Test
  void testFrom() {
    String json = "{\"name\":\"test\",\"value\":456}";
    TestBean bean = JacksonHelper.from(json, (Class<TestBean>) TestBean.class);
    assertNotNull(bean);
    assertEquals("test", bean.getName());
    assertEquals(456, bean.getValue());
  }

  @Test
  void testStrNull() {
    assertNull(JacksonHelper.str(null));
  }

  @Test
  void testFromNull() {
    assertNull(JacksonHelper.from((String) null, TestBean.class));
    assertNull(JacksonHelper.from((byte[]) null, TestBean.class));
  }

  @Test
  void testPretty() {
    TestBean bean = new TestBean("test", 100);
    String json = JacksonHelper.pretty(bean);
    assertNotNull(json);
  }

  @Test
  void testStrTwoArgDelegates() {

    assertEquals(JacksonHelper.pretty(BEAN), JacksonHelper.str(BEAN, true));
    assertNull(JacksonHelper.str(null, false));
  }

  @Test
  void testBytesDelegates() {
    byte[] bytes = JacksonHelper.bytes(BEAN, false);
    assertNotNull(bytes);
    assertEquals(BEAN.getName(), JacksonHelper.from(bytes, TestBean.class).getName());
    assertNull(JacksonHelper.bytes(null, false));
  }

  @Test
  void testByteBufferDelegates() {
    ByteBuffer buf = JacksonHelper.byteBuffer(BEAN, false);
    assertNotNull(buf);
    assertEquals(BEAN.getValue(), JacksonHelper.from(buf, TestBean.class).getValue());
    assertNull(JacksonHelper.byteBuffer(null, false));
  }

  @Test
  void testFromStringTypeReferenceDelegates() {
    List<String> list = JacksonHelper.from("[\"a\",\"b\"]", new TypeReference<List<String>>() {});
    assertEquals(List.of("a", "b"), list);
    assertNull(JacksonHelper.from((String) null, new TypeReference<List<String>>() {}));
  }

  @Test
  void testFromInputStreamDelegates() {

    byte[] raw = BEAN_JSON.getBytes(StandardCharsets.UTF_8);
    InputStream s1 = new ByteArrayInputStream(raw);
    assertEquals(BEAN.getName(), JacksonHelper.from(s1, TestBean.class).getName());
    InputStream s2 = new ByteArrayInputStream(raw);
    assertEquals(
        BEAN.getValue(), JacksonHelper.from(s2, new TypeReference<TestBean>() {}).getValue());
    assertNull(JacksonHelper.from((InputStream) null, TestBean.class));
    assertNull(JacksonHelper.from((InputStream) null, new TypeReference<TestBean>() {}));
  }

  @Test
  void testFromByteBufferDelegates() {
    byte[] raw = BEAN_JSON.getBytes(StandardCharsets.UTF_8);
    assertEquals(
        BEAN.getName(), JacksonHelper.from(ByteBuffer.wrap(raw), TestBean.class).getName());
    assertEquals(
        BEAN.getValue(),
        JacksonHelper.from(ByteBuffer.wrap(raw), new TypeReference<TestBean>() {}).getValue());
    assertNull(JacksonHelper.from((ByteBuffer) null, TestBean.class));
    assertNull(JacksonHelper.from((ByteBuffer) null, new TypeReference<TestBean>() {}));
  }

  @Test
  void testFromBytesTypeReferenceDelegates() {
    byte[] raw = BEAN_JSON.getBytes(StandardCharsets.UTF_8);
    assertEquals(
        BEAN.getName(), JacksonHelper.from(raw, new TypeReference<TestBean>() {}).getName());
    assertNull(JacksonHelper.from((byte[]) null, new TypeReference<TestBean>() {}));
  }

  @Test
  void testFromJsonNodeDelegates() {
    JsonNode node = JacksonHelper.readTree(BEAN_JSON);
    assertNotNull(node);
    assertEquals(BEAN.getName(), JacksonHelper.from(node, TestBean.class).getName());
    assertEquals(
        BEAN.getValue(), JacksonHelper.from(node, new TypeReference<TestBean>() {}).getValue());
    assertNull(JacksonHelper.from((JsonNode) null, TestBean.class));
    assertNull(JacksonHelper.from((JsonNode) null, new TypeReference<TestBean>() {}));
  }

  @Test
  void testReadTreeDelegates() {
    JsonNode node = JacksonHelper.readTree(BEAN_JSON);
    assertNotNull(node);
    assertEquals(456, node.get("value").asInt());
    assertNull(JacksonHelper.readTree(null));
  }

  static class TestBean {
    private String name;
    private int value;

    TestBean() {}

    TestBean(String name, int value) {
      this.name = name;
      this.value = value;
    }

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }

    public int getValue() {
      return value;
    }

    public void setValue(int value) {
      this.value = value;
    }
  }
}
