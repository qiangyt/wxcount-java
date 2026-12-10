/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.json;

import jakarta.annotation.Nonnull;
import java.io.InputStream;
import java.nio.ByteBuffer;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;

@SuppressWarnings("PMD.TooManyMethods")
public final class JacksonHelper {

  public static final Jackson DEFAULT = new Jackson();

  private JacksonHelper() {}

  public static String str(Object object) {
    return DEFAULT.str(object, false);
  }

  public static String pretty(Object object) {
    return DEFAULT.pretty(object);
  }

  public static String str(Object object, boolean pretty) {
    return DEFAULT.str(object, pretty);
  }

  public static byte[] bytes(Object obj, boolean pretty) {
    return DEFAULT.bytes(obj, pretty);
  }

  public static ByteBuffer byteBuffer(Object obj, boolean pretty) {
    return DEFAULT.byteBuffer(obj, pretty);
  }

  public static <T> T from(String json, @Nonnull Class<T> clazz) {
    return DEFAULT.from(json, clazz);
  }

  public static <T> T from(String json, @Nonnull TypeReference<T> typeReference) {
    return DEFAULT.from(json, typeReference);
  }

  public static <T> T from(InputStream stream, @Nonnull Class<T> clazz) {
    return DEFAULT.from(stream, clazz);
  }

  public static <T> T from(InputStream stream, @Nonnull TypeReference<T> typeReference) {
    return DEFAULT.from(stream, typeReference);
  }

  public static <T> T from(ByteBuffer buf, @Nonnull Class<T> clazz) {
    return DEFAULT.from(buf, clazz);
  }

  public static <T> T from(ByteBuffer buf, @Nonnull TypeReference<T> typeReference) {
    return DEFAULT.from(buf, typeReference);
  }

  public static <T> T from(byte[] json, @Nonnull Class<T> clazz) {
    return DEFAULT.from(json, clazz);
  }

  public static <T> T from(byte[] json, @Nonnull TypeReference<T> typeReference) {
    return DEFAULT.from(json, typeReference);
  }

  public static <T> T from(JsonNode jsonNode, @Nonnull Class<T> clazz) {
    return DEFAULT.from(jsonNode, clazz);
  }

  public static <T> T from(JsonNode jsonNode, @Nonnull TypeReference<T> typeReference) {
    return DEFAULT.from(jsonNode, typeReference);
  }

  public static JsonNode readTree(String json) {
    return DEFAULT.readTree(json);
  }
}
