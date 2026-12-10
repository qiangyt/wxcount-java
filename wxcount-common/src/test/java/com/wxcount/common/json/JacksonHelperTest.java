/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.json;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JacksonHelperTest {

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
