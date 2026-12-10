/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.hatchet.sdk.SamplePojoTypes.SampleInput;
import com.wxcount.hatchet.sdk.SamplePojoTypes.SampleOutput;
import com.wxcount.hatchet.sdk.SamplePojoTypes.Status;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PojoRoundTripMapperTest {

  private final PojoStructMapper mapper = new PojoStructMapper();

  @Test
  void mapToJsonThenFromEnvelopeToPojo_preservesAllFieldTypes() {
    Map<String, Object> inputMap = new LinkedHashMap<>();
    inputMap.put("tenantCode", "e2e-tenant-pojo-001");
    inputMap.put("count", 42);
    Map<String, Object> nested = new LinkedHashMap<>();
    nested.put("items", List.of("alpha", "beta", "gamma"));
    nested.put("attributes", Map.of("source", "e2e", "version", "v1"));
    inputMap.put("nested", nested);
    inputMap.put("status", "ACTIVE");
    inputMap.put("timestamp", "2026-06-25T12:34:56.789Z");
    inputMap.put("tags", List.of("t1", "t2", "t3", "t4"));
    inputMap.put("counts", Map.of("a", 100, "b", 200, "c", 300));

    String triggerInputJson = mapper.toJson(inputMap);
    String envelopeJson =
        "{"
            + "\"input\": "
            + triggerInputJson
            + ","
            + "\"parents\": {},"
            + "\"triggers\": {\"filter_payload\": null},"
            + "\"overrides\": null,"
            + "\"user_data\": null,"
            + "\"triggered_by\": \"manual\""
            + "}";

    SampleInput input = mapper.extractInputFromEnvelope(envelopeJson, SampleInput.class);

    assertThat(input.tenantCode()).isEqualTo("e2e-tenant-pojo-001");
    assertThat(input.count()).isEqualTo(42L);
    assertThat(input.nested().items()).containsExactly("alpha", "beta", "gamma");
    assertThat(input.nested().attributes())
        .containsEntry("source", "e2e")
        .containsEntry("version", "v1");
    assertThat(input.status()).isEqualTo(Status.ACTIVE);
    assertThat(input.timestamp()).isEqualTo(Instant.parse("2026-06-25T12:34:56.789Z"));
    assertThat(input.tags()).containsExactly("t1", "t2", "t3", "t4");
    assertThat(input.counts())
        .containsEntry("a", 100L)
        .containsEntry("b", 200L)
        .containsEntry("c", 300L);

    SampleOutput output = SampleOutput.from(input);
    assertThat(output.tenantCode()).isEqualTo("e2e-tenant-pojo-001");
    assertThat(output.tagCount()).isEqualTo(4);
    assertThat(output.nestedItemCount()).isEqualTo(3);
    assertThat(output.statusName()).isEqualTo("ACTIVE");
    assertThat(output.countsSum()).isEqualTo(600L);
  }
}
