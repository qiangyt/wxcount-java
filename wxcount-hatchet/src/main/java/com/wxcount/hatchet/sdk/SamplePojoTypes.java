/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@SuppressWarnings("PMD.MissingStaticMethodInNonInstantiatableClass")
public final class SamplePojoTypes {

  private SamplePojoTypes() {}

  public record SampleInput(
      String tenantCode,
      long count,
      Nested nested,
      Status status,
      Instant timestamp,
      List<String> tags,
      Map<String, Long> counts) {

    public SampleInput {
      if (tenantCode == null) {
        throw new HatchetArgumentException("tenantCode must not be null");
      }
      nested = nested == null ? new Nested(List.of(), Map.of()) : nested;
      status = status == null ? Status.PENDING : status;
      timestamp = timestamp == null ? Instant.EPOCH : timestamp;
      tags = tags == null ? List.of() : List.copyOf(tags);
      counts = counts == null ? Map.of() : Map.copyOf(counts);
    }
  }

  public record SampleOutput(
      String tenantCode,
      int tagCount,
      int nestedItemCount,
      String statusName,
      String timestampIso,
      long countsSum) {

    public static SampleOutput from(SampleInput input) {
      long sum = input.counts().values().stream().mapToLong(Long::longValue).sum();
      return new SampleOutput(
          input.tenantCode(),
          input.tags().size(),
          input.nested().items().size(),
          input.status().name(),
          input.timestamp().toString(),
          sum);
    }
  }

  public record Nested(List<String> items, Map<String, String> attributes) {
    public Nested {
      items = items == null ? List.of() : List.copyOf(items);
      attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }
  }

  public enum Status {
    ACTIVE,
    INACTIVE,
    PENDING
  }

  public record MultiStepInput(String tenantCode, String rawText) {

    public MultiStepInput {
      if (tenantCode == null) {
        throw new HatchetArgumentException("tenantCode must not be null");
      }
      if (rawText == null) {
        rawText = "";
      }
    }
  }

  public record IrData(String tenantCode, List<String> tokens, int tokenCount, Instant parsedAt) {

    public IrData {
      if (tenantCode == null) {
        throw new HatchetArgumentException("tenantCode must not be null");
      }
      tokens = tokens == null ? List.of() : List.copyOf(tokens);
      parsedAt = parsedAt == null ? Instant.EPOCH : parsedAt;
    }
  }

  public record EnrichedResult(
      String tenantCode, int tokenCount, String firstToken, String parsedAtIso, String summary) {

    public static EnrichedResult from(IrData irData) {
      String first = irData.tokens().isEmpty() ? "(empty)" : irData.tokens().get(0);
      String summary =
          "tenant=" + irData.tenantCode() + " tokens=" + irData.tokenCount() + " first=" + first;
      return new EnrichedResult(
          irData.tenantCode(), irData.tokenCount(), first, irData.parsedAt().toString(), summary);
    }
  }
}
