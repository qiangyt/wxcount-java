/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.json;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;

class JacksonTest {

  record Point(int x, String name) {}

  private static final Point POINT = new Point(1, "p");
  private static final String POINT_JSON = "{\"x\":1,\"name\":\"p\"}";

  private final Jackson jackson = new Jackson();

  @Test
  void testInitMapperMissingPrimitiveField() {

    ObjectMapper mapper = Jackson.initMapper(new ObjectMapper());
    Point point = new Jackson(mapper).from("{}", Point.class);
    assertNotNull(point);
    assertEquals(0, point.x());
    assertNull(point.name());
  }

  @Test
  void testInitMapperImmutableSemantics() {

    ObjectMapper original = new ObjectMapper();
    ObjectMapper configured = Jackson.initMapper(original);
    assertNotSame(original, configured);
  }

  @Test
  void testStrNull() {
    assertNull(jackson.str(null));
  }

  @Test
  void testPrettyNull() {
    assertNull(jackson.pretty(null));
  }

  @Test
  void testStrMap() {
    assertEquals("{\"a\":1}", jackson.str(Map.of("a", 1)));
  }

  @Test
  void testPrettyContainsNewline() {
    String pretty = jackson.pretty(Map.of("a", 1));
    assertNotNull(pretty);
    assertTrue(pretty.contains("\n"), "pretty output should contain a newline: " + pretty);
  }

  @Test
  void testBytesNull() {
    assertNull(jackson.bytes(null, false));
  }

  @Test
  void testBytesRoundTrip() {
    byte[] bytes = jackson.bytes(POINT, false);
    assertNotNull(bytes);
    assertEquals(POINT, jackson.from(bytes, Point.class));
  }

  private static List<Point> bigPayload() {
    List<Point> points = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      points.add(new Point(i, "point-name-" + i));
    }
    return points;
  }

  @Test
  void testBytesMultiSegmentNotTruncated() {
    List<Point> payload = bigPayload();
    String json = jackson.str(payload);
    assertTrue(
        json.getBytes(StandardCharsets.UTF_8).length > 500,
        "fixture should exceed a single 500B segment, actual "
            + json.getBytes(StandardCharsets.UTF_8).length);

    byte[] bytes = jackson.bytes(payload, false);
    assertNotNull(bytes);
    assertEquals(json, new String(bytes, StandardCharsets.UTF_8));
    assertEquals(payload, jackson.from(bytes, new TypeReference<List<Point>>() {}));
  }

  @Test
  void testByteBufferMultiSegmentNotTruncated() {
    List<Point> payload = bigPayload();
    ByteBuffer buf = jackson.byteBuffer(payload, false);
    assertNotNull(buf);
    assertEquals(payload, jackson.from(buf, new TypeReference<List<Point>>() {}));
  }

  @Test
  void testByteBufferNull() {
    assertNull(jackson.byteBuffer(null, false));
  }

  @Test
  void testByteBufferRoundTrip() {
    ByteBuffer buf = jackson.byteBuffer(POINT, false);
    assertNotNull(buf);
    assertEquals(POINT, jackson.from(buf, Point.class));
  }

  @Test
  void testByteBufferPrettyMatchesPrettyString() {
    ByteBuffer buf = jackson.byteBuffer(POINT, true);
    assertNotNull(buf);
    assertEquals(jackson.pretty(POINT), StandardCharsets.UTF_8.decode(buf.duplicate()).toString());
  }

  @Test
  void testByteBufferSerializeFailure() {

    List<Object> selfRef = new ArrayList<>();
    selfRef.add(selfRef);
    SystemException e =
        assertThrows(SystemException.class, () -> jackson.byteBuffer(selfRef, false));
    assertEquals(SystemErrorCode.INTERNAL_ERROR, e.getErrorCode());
  }

  @Test
  void testFromStringClassBlank() {
    assertNull(jackson.from("", Point.class));
    assertNull(jackson.from(" ", Point.class));
    assertNull(jackson.from((String) null, Point.class));
  }

  @Test
  void testFromStringClassValid() {
    assertEquals(POINT, jackson.from(POINT_JSON, Point.class));
  }

  @Test
  void testFromStringClassInvalid() {
    SystemException e =
        assertThrows(SystemException.class, () -> jackson.from("{not json", Point.class));
    assertEquals(SystemErrorCode.INTERNAL_ERROR, e.getErrorCode());
  }

  @Test
  void testFromStringTypeReferenceBlank() {
    TypeReference<List<String>> type = new TypeReference<>() {};
    assertNull(jackson.from("", type));
    assertNull(jackson.from(" ", type));
    assertNull(jackson.from((String) null, type));
  }

  @Test
  void testFromStringTypeReferenceValid() {
    List<String> list = jackson.from("[\"a\",\"b\"]", new TypeReference<List<String>>() {});
    assertEquals(List.of("a", "b"), list);
  }

  @Test
  void testFromStringTypeReferenceInvalid() {
    TypeReference<List<String>> type = new TypeReference<>() {};
    SystemException e = assertThrows(SystemException.class, () -> jackson.from("{not json", type));
    assertEquals(SystemErrorCode.INTERNAL_ERROR, e.getErrorCode());
  }

  @Test
  void testFromInputStreamNull() {
    assertNull(jackson.from((InputStream) null, Point.class));
    assertNull(jackson.from((InputStream) null, new TypeReference<Point>() {}));
  }

  @Test
  void testFromInputStreamValid() {
    InputStream stream = new ByteArrayInputStream(POINT_JSON.getBytes(StandardCharsets.UTF_8));
    assertEquals(POINT, jackson.from(stream, Point.class));

    InputStream stream2 = new ByteArrayInputStream(POINT_JSON.getBytes(StandardCharsets.UTF_8));
    assertEquals(POINT, jackson.from(stream2, new TypeReference<Point>() {}));
  }

  @Test
  void testFromInputStreamInvalid() {
    InputStream stream = new ByteArrayInputStream("{not json".getBytes(StandardCharsets.UTF_8));
    SystemException e =
        assertThrows(SystemException.class, () -> jackson.from(stream, Point.class));
    assertEquals(SystemErrorCode.INTERNAL_ERROR, e.getErrorCode());

    InputStream stream2 = new ByteArrayInputStream("{not json".getBytes(StandardCharsets.UTF_8));
    TypeReference<Point> type = new TypeReference<>() {};
    SystemException e2 = assertThrows(SystemException.class, () -> jackson.from(stream2, type));
    assertEquals(SystemErrorCode.INTERNAL_ERROR, e2.getErrorCode());
  }

  @Test
  void testFromByteBufferNull() {
    assertNull(jackson.from((ByteBuffer) null, Point.class));
    assertNull(jackson.from((ByteBuffer) null, new TypeReference<Point>() {}));
  }

  @Test
  void testFromByteBufferHeapValid() {

    ByteBuffer heap = ByteBuffer.wrap(POINT_JSON.getBytes(StandardCharsets.UTF_8));
    assertTrue(heap.hasArray());
    assertEquals(POINT, jackson.from(heap, Point.class));

    ByteBuffer heap2 = ByteBuffer.wrap(POINT_JSON.getBytes(StandardCharsets.UTF_8));
    assertEquals(POINT, jackson.from(heap2, new TypeReference<Point>() {}));
  }

  @Test
  void testFromByteBufferDirectValid() {

    byte[] raw = POINT_JSON.getBytes(StandardCharsets.UTF_8);
    ByteBuffer direct = ByteBuffer.allocateDirect(raw.length);
    direct.put(raw);
    direct.flip();
    assertFalse(direct.hasArray());
    assertEquals(POINT, jackson.from(direct, Point.class));

    ByteBuffer direct2 = ByteBuffer.allocateDirect(raw.length);
    direct2.put(raw);
    direct2.flip();
    assertEquals(POINT, jackson.from(direct2, new TypeReference<Point>() {}));
  }

  @Test
  void testFromByteBufferInvalid() {
    ByteBuffer buf = ByteBuffer.wrap("{not json".getBytes(StandardCharsets.UTF_8));
    SystemException e = assertThrows(SystemException.class, () -> jackson.from(buf, Point.class));
    assertEquals(SystemErrorCode.INTERNAL_ERROR, e.getErrorCode());

    ByteBuffer buf2 = ByteBuffer.wrap("{not json".getBytes(StandardCharsets.UTF_8));
    TypeReference<Point> type = new TypeReference<>() {};
    SystemException e2 = assertThrows(SystemException.class, () -> jackson.from(buf2, type));
    assertEquals(SystemErrorCode.INTERNAL_ERROR, e2.getErrorCode());
  }

  @Test
  void testFromBytesNullAndEmpty() {
    assertNull(jackson.from((byte[]) null, Point.class));
    assertNull(jackson.from(new byte[0], Point.class));
    assertNull(jackson.from((byte[]) null, new TypeReference<Point>() {}));
    assertNull(jackson.from(new byte[0], new TypeReference<Point>() {}));
  }

  @Test
  void testFromBytesValid() {
    byte[] raw = POINT_JSON.getBytes(StandardCharsets.UTF_8);
    assertEquals(POINT, jackson.from(raw, Point.class));
    assertEquals(POINT, jackson.from(raw, new TypeReference<Point>() {}));
  }

  @Test
  void testFromBytesInvalid() {
    byte[] raw = "{not json".getBytes(StandardCharsets.UTF_8);
    SystemException e = assertThrows(SystemException.class, () -> jackson.from(raw, Point.class));
    assertEquals(SystemErrorCode.INTERNAL_ERROR, e.getErrorCode());

    TypeReference<Point> type = new TypeReference<>() {};
    SystemException e2 = assertThrows(SystemException.class, () -> jackson.from(raw, type));
    assertEquals(SystemErrorCode.INTERNAL_ERROR, e2.getErrorCode());
  }

  @Test
  void testFromJsonNodeNull() {
    assertNull(jackson.from((JsonNode) null, Point.class));
    assertNull(jackson.from((JsonNode) null, new TypeReference<Point>() {}));
  }

  @Test
  void testFromJsonNodeValid() {
    JsonNode node = jackson.readTree(POINT_JSON);
    assertNotNull(node);
    assertEquals(POINT, jackson.from(node, Point.class));
    assertEquals(POINT, jackson.from(node, new TypeReference<Point>() {}));
  }

  @Test
  void testFromJsonNodeClassInvalid() {

    JsonNode node = jackson.readTree("\"oops\"");
    SystemException e = assertThrows(SystemException.class, () -> jackson.from(node, Point.class));
    assertEquals(SystemErrorCode.INTERNAL_ERROR, e.getErrorCode());
  }

  @Test
  void testFromJsonNodeTypeReferenceInvalid() {
    JsonNode node = jackson.readTree("\"oops\"");
    SystemException e =
        assertThrows(
            SystemException.class, () -> jackson.from(node, new TypeReference<Point>() {}));
    assertEquals(SystemErrorCode.INTERNAL_ERROR, e.getErrorCode());
  }

  @Test
  void testReadTreeNull() {
    assertNull(jackson.readTree(null));
  }

  @Test
  void testReadTreeValid() {
    JsonNode node = jackson.readTree(POINT_JSON);
    assertNotNull(node);
    assertEquals(1, node.get("x").asInt());
  }

  @Test
  void testReadTreeInvalid() {
    SystemException e = assertThrows(SystemException.class, () -> jackson.readTree("{not json"));
    assertEquals(SystemErrorCode.INTERNAL_ERROR, e.getErrorCode());
  }
}
