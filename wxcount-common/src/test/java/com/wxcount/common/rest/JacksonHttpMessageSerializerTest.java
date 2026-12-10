/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.rest;

import com.wxcount.common.exception.SystemException;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("JacksonHttpMessageSerializer")
class JacksonHttpMessageSerializerTest {

  private JacksonHttpMessageSerializer serializer;

  @BeforeEach
  void setUp() {
    serializer = new JacksonHttpMessageSerializer();
  }

  @Test
  @DisplayName("serialize: Pojo -> JSON string")
  void serialize_pojoToJson() {
    String json = serializer.serialize(new SamplePojo("foo", 42));
    assertEquals("{\"name\":\"foo\",\"age\":42}", json);
  }

  @Test
  void serialize_nullBodyReturnsNullObject() {
    assertNull(serializer.serialize(null));
  }

  @Test
  @DisplayName("deserialize: JSON -> Pojo (Class type)")
  void deserialize_jsonToPojoByClass() {
    SamplePojo pojo = serializer.deserialize("{\"name\":\"foo\",\"age\":42}", SamplePojo.class);
    assertEquals("foo", pojo.name);
    assertEquals(42, pojo.age);
  }

  @Test
  @DisplayName("deserialize: JSON -> List<SamplePojo> (TypeReference generic)")
  void deserialize_jsonToListByTypeReference() {
    List<SamplePojo> list =
        serializer.deserialize(
            "[{\"name\":\"foo\",\"age\":42}]", new TypeReference<List<SamplePojo>>() {});
    assertEquals(1, list.size());
    assertEquals("foo", list.get(0).name);
  }

  @Test
  @DisplayName("serialize unserializable object (cyclic reference) -> throws SystemException")
  void serialize_unserializable_throwsIOException() {

    java.util.Map<String, Object> cyclic = new java.util.HashMap<>();
    cyclic.put("self", cyclic);
    assertThrows(SystemException.class, () -> serializer.serialize(cyclic));
  }
}
