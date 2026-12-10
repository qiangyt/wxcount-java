/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.google.protobuf.Struct;
import com.google.protobuf.util.JsonFormat;
import com.wxcount.common.json.Jackson;
import com.wxcount.common.json.JacksonHelper;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@SuppressWarnings({
  "PMD.UnnecessaryImport",
  "PMD.CyclomaticComplexity"
})
public class PojoStructMapper {

  private final Jackson jackson;
  private final JsonFormat.Parser structParser;
  private final JsonFormat.Printer structPrinter;

  public PojoStructMapper() {
    this(JacksonHelper.DEFAULT);
  }

  public PojoStructMapper(Jackson jackson) {
    this.jackson = jackson;
    this.structParser = JsonFormat.parser();
    this.structPrinter = JsonFormat.printer();
  }

  public Struct toStruct(Object pojo) {
    if (pojo == null) {
      throw new HatchetMappingException("pojo must not be null");
    }
    try {
      String json = jackson.objectMapper().writeValueAsString(pojo);
      Struct.Builder builder = Struct.newBuilder();
      structParser.merge(json, builder);
      return builder.build();
    } catch (JacksonException e) {
      String msg = e.getMessage();
      String message = msg == null ? "" : msg.toLowerCase(Locale.ROOT);
      if (message.contains("cyclic") || message.contains("circular") || message.contains("loop")) {
        throw new HatchetMappingException(
            "circular reference detected in " + pojo.getClass().getName(), e);
      }
      if (e.getPath() != null
          && !e.getPath().isEmpty()
          && e.getPath().get(e.getPath().size() - 1).from() != null) {
        throw new HatchetMappingException(
            "unsupported field type in " + pojo.getClass().getName() + ": " + e.getMessage(), e);
      }
      throw new HatchetMappingException("POJO mapping failed: " + e.getMessage(), e);
    } catch (IOException e) {
      throw new HatchetMappingException("POJO mapping failed: " + e.getMessage(), e);
    }
  }

  public <T> T fromStruct(Struct struct, Class<T> clazz) {
    if (struct == null) {
      throw new HatchetMappingException("struct must not be null");
    }
    try {
      String json = structPrinter.print(struct);
      return jackson.objectMapper().readValue(json, clazz);
    } catch (IOException e) {
      throw new HatchetMappingException(
          "Struct → " + clazz.getName() + " mapping failed: " + e.getMessage(), e);
    }
  }

  public String toJson(Object pojo) {
    if (pojo == null) {
      throw new HatchetMappingException("pojo must not be null");
    }
    try {
      return jackson.objectMapper().writeValueAsString(pojo);
    } catch (JacksonException e) {
      String msg = e.getMessage();
      String message = msg == null ? "" : msg.toLowerCase(Locale.ROOT);
      if (message.contains("cyclic") || message.contains("circular") || message.contains("loop")) {
        throw new HatchetMappingException(
            "circular reference detected in " + pojo.getClass().getName(), e);
      }
      throw new HatchetMappingException("POJO mapping failed: " + e.getMessage(), e);
    }
  }

  public <T> T fromJson(String json, Class<T> clazz) {
    if (json == null) {
      throw new HatchetMappingException("json must not be null");
    }
    if (clazz == null) {
      throw new HatchetMappingException("clazz must not be null");
    }
    try {
      return jackson.objectMapper().readValue(json, clazz);
    } catch (JacksonException e) {
      throw new HatchetMappingException(
          "JSON → " + clazz.getName() + " mapping failed: " + e.getMessage(), e);
    }
  }

  public <T> T extractInputFromEnvelope(String envelopeJson, Class<T> clazz) {
    if (envelopeJson == null) {
      throw new HatchetMappingException("envelopeJson must not be null");
    }
    if (clazz == null) {
      throw new HatchetMappingException("clazz must not be null");
    }
    JsonNode root;
    try {
      root = jackson.objectMapper().readTree(envelopeJson);
    } catch (JacksonException e) {
      throw new HatchetMappingException("envelope JSON parse failed: " + e.getMessage(), e);
    }
    if (root == null || root.isNull() || !root.isObject()) {
      throw new HatchetMappingException(
          "envelope must be a JSON object (got "
              + (root == null ? "null" : root.getNodeType())
              + ")");
    }
    ObjectNode obj = (ObjectNode) root;
    JsonNode inputField = obj.get("input");
    String inputJson;
    if (inputField == null) {

      inputJson = envelopeJson;
    } else if (inputField.isNull()) {
      throw new HatchetMappingException(
          "envelope.input is null (trigger input missing — call trigger().withInput(pojo) before run())");
    } else if (inputField.isObject() || inputField.isArray() || inputField.isValueNode()) {
      inputJson = inputField.toString();
    } else {
      throw new HatchetMappingException(
          "envelope.input has unexpected type: " + inputField.getNodeType());
    }
    return fromJson(inputJson, clazz);
  }

  public Map<String, String> extractParentsFromEnvelope(String envelopeJson) {
    if (envelopeJson == null) {
      throw new HatchetMappingException("envelopeJson must not be null");
    }
    JsonNode root;
    try {
      root = jackson.objectMapper().readTree(envelopeJson);
    } catch (JacksonException e) {
      throw new HatchetMappingException("envelope JSON parse failed: " + e.getMessage(), e);
    }
    if (root == null || root.isNull() || !root.isObject()) {
      throw new HatchetMappingException(
          "envelope must be a JSON object (got "
              + (root == null ? "null" : root.getNodeType())
              + ")");
    }
    JsonNode parentsField = root.get("parents");
    if (parentsField == null || parentsField.isNull()) {
      return Map.of();
    }
    if (!parentsField.isObject()) {
      throw new HatchetMappingException(
          "envelope.parents must be a JSON object (got " + parentsField.getNodeType() + ")");
    }
    @SuppressWarnings("PMD.UseConcurrentHashMap")
    Map<String, String> result = new HashMap<>();
    parentsField
        .properties()
        .forEach(
            entry -> {
              JsonNode valueNode = entry.getValue();
              if (valueNode == null || valueNode.isNull()) {
                return;
              }
              result.put(entry.getKey(), valueNode.toString());
            });
    return result;
  }
}
