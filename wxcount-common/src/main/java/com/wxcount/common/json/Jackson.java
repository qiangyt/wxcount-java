/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.json;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import com.wxcount.common.misc.StringHelper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.annotation.Nonnull;
import java.io.InputStream;
import java.nio.ByteBuffer;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.core.util.ByteArrayBuilder;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SuppressWarnings({"PMD.GodClass", "PMD.TooManyMethods"})
public class Jackson {

  public final ObjectMapper mapper;

  public ObjectMapper objectMapper() {
    return this.mapper;
  }

  public Jackson(@Nonnull ObjectMapper mapper) {
    this.mapper = mapper;
  }

  public Jackson() {
    this(buildDefaultMapper());
  }

  @Nonnull
  public static ObjectMapper buildDefaultMapper() {
    return initMapper(new ObjectMapper());
  }

  @Nonnull
  public static ObjectMapper initMapper(@Nonnull ObjectMapper mapper) {
    return mapper.rebuild().disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build();
  }

  public String str(Object object) {
    return str(object, false);
  }

  public String pretty(Object object) {
    return str(object, true);
  }

  public String str(Object object, boolean pretty) {
    if (object == null) {
      return null;
    }

    try {
      ObjectMapper m = objectMapper();
      if (pretty) {
        return m.writerWithDefaultPrettyPrinter().writeValueAsString(object);
      }
      return m.writeValueAsString(object);
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR, "Failed to serialize object to JSON", e);
    }
  }

  @SuppressWarnings("PMD.ReturnEmptyCollectionRatherThanNull")
  @SuppressFBWarnings("PZLA_PREFER_ZERO_LENGTH_ARRAYS")
  public byte[] bytes(Object obj, boolean pretty) {
    if (obj == null) {
      return null;
    }

    ByteBuffer buf = byteBuffer(obj, pretty);
    byte[] out = new byte[buf.remaining()];
    buf.get(out);
    return out;
  }

  public ByteBuffer byteBuffer(Object obj, boolean pretty) {
    if (obj == null) {
      return null;
    }

    try (ByteArrayBuilder buf = new ByteArrayBuilder()) {
      if (pretty) {
        objectMapper().writerWithDefaultPrettyPrinter().writeValue(buf, obj);
      } else {
        objectMapper().writeValue(buf, obj);
      }

      return ByteBuffer.wrap(buf.getCurrentSegment(), 0, buf.getCurrentSegmentLength());
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR, "Failed to serialize object to byte buffer", e);
    }
  }

  public <T> T from(String json, @Nonnull Class<T> clazz) {
    if (StringHelper.isBlank(json)) {
      return null;
    }

    try {
      return objectMapper().readValue(json, clazz);
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR,
          "Failed to deserialize JSON string to " + clazz.getName(),
          e);
    }
  }

  public <T> T from(String json, @Nonnull TypeReference<T> typeReference) {
    if (StringHelper.isBlank(json)) {
      return null;
    }

    try {
      return objectMapper().readValue(json, typeReference);
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR, "Failed to deserialize JSON string", e);
    }
  }

  public <T> T from(InputStream stream, @Nonnull Class<T> clazz) {
    if (stream == null) {
      return null;
    }

    try {
      return objectMapper().readValue(stream, clazz);
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR,
          "Failed to deserialize JSON stream to " + clazz.getName(),
          e);
    }
  }

  public <T> T from(InputStream stream, @Nonnull TypeReference<T> typeReference) {
    if (stream == null) {
      return null;
    }

    try {
      return objectMapper().readValue(stream, typeReference);
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR,
          "Failed to deserialize JSON stream to " + typeReference,
          e);
    }
  }

  public <T> T from(ByteBuffer buf, @Nonnull Class<T> clazz) {
    if (buf == null) {
      return null;
    }

    try {
      if (!buf.hasArray()) {
        byte[] bytes = new byte[buf.remaining()];
        buf.get(bytes);
        return objectMapper().readValue(bytes, clazz);
      }

      final int offset = buf.arrayOffset();
      return objectMapper().readValue(buf.array(), offset + buf.position(), buf.remaining(), clazz);
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR,
          "Failed to deserialize JSON byte buffer to " + clazz.getName(),
          e);
    }
  }

  public <T> T from(ByteBuffer buf, @Nonnull TypeReference<T> typeReference) {
    if (buf == null) {
      return null;
    }

    try {
      if (!buf.hasArray()) {
        byte[] bytes = new byte[buf.remaining()];
        buf.get(bytes);
        return objectMapper().readValue(bytes, typeReference);
      }

      final int offset = buf.arrayOffset();
      return objectMapper()
          .readValue(buf.array(), offset + buf.position(), buf.remaining(), typeReference);
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR,
          "Failed to deserialize JSON byte buffer to " + typeReference,
          e);
    }
  }

  public <T> T from(byte[] json, @Nonnull Class<T> clazz) {
    if (json == null || json.length == 0) {
      return null;
    }

    try {
      return objectMapper().readValue(json, clazz);
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR,
          "Failed to deserialize JSON byte[] to " + clazz.getName(),
          e);
    }
  }

  public <T> T from(byte[] json, @Nonnull TypeReference<T> typeReference) {
    if (json == null || json.length == 0) {
      return null;
    }

    try {
      return objectMapper().readValue(json, typeReference);
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR,
          "Failed to deserialize JSON byte[] to " + typeReference,
          e);
    }
  }

  public <T> T from(JsonNode jsonNode, @Nonnull Class<T> clazz) {
    if (jsonNode == null) {
      return null;
    }

    try {
      return objectMapper().treeToValue(jsonNode, clazz);
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR,
          "Failed to deserialize JsonNode to " + clazz.getName(),
          e);
    }
  }

  public <T> T from(JsonNode jsonNode, @Nonnull TypeReference<T> typeReference) {
    if (jsonNode == null) {
      return null;
    }

    try {
      return objectMapper().treeToValue(jsonNode, typeReference);
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR, "Failed to deserialize JsonNode to " + typeReference, e);
    }
  }

  public JsonNode readTree(String json) {
    if (json == null) {
      return null;
    }

    try {
      return objectMapper().readTree(json);
    } catch (JacksonException e) {
      throw new SystemException(
          SystemErrorCode.INTERNAL_ERROR, "Failed to parse JSON string to JsonNode", e);
    }
  }
}
