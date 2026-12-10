/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.google.protobuf.Struct;
import com.google.protobuf.Value;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PojoStructMapperTest {

  private final PojoStructMapper mapper = new PojoStructMapper();

  @Test
  void toStruct_andFromStruct_basicPojos_shouldRoundTrip() {
    SampleInput input = new SampleInput("tenant-001", 42L, 3.14, true);

    Struct struct = mapper.toStruct(input);

    assertThat(struct.getFieldsMap())
        .containsEntry("tenantCode", Value.newBuilder().setStringValue("tenant-001").build())
        .containsEntry("docId", Value.newBuilder().setNumberValue(42.0).build())
        .containsEntry("score", Value.newBuilder().setNumberValue(3.14).build())
        .containsEntry("enabled", Value.newBuilder().setBoolValue(true).build());

    SampleInput roundTripped = mapper.fromStruct(struct, SampleInput.class);
    assertThat(roundTripped).isEqualTo(input);
  }

  @Test
  void toStruct_nestedPojo_shouldRoundTrip() {
    Address address = new Address("Beijing", "Chaoyang");
    Person person = new Person("alice", 30, address);

    Struct struct = mapper.toStruct(person);
    Person roundTripped = mapper.fromStruct(struct, Person.class);

    assertThat(roundTripped).isEqualTo(person);
    assertThat(roundTripped.address().city()).isEqualTo("Beijing");
  }

  @Test
  void toStruct_collections_shouldRoundTrip() {
    CollectionSample sample =
        new CollectionSample(List.of("a", "b", "c"), Map.of("k1", 1, "k2", 2));

    Struct struct = mapper.toStruct(sample);
    CollectionSample roundTripped = mapper.fromStruct(struct, CollectionSample.class);

    assertThat(roundTripped.tags()).containsExactly("a", "b", "c");
    assertThat(roundTripped.scores()).containsEntry("k1", 1).containsEntry("k2", 2);
  }

  @Test
  void toStruct_enum_shouldRoundTripAsStructValue() {
    EnumSample sample = new EnumSample(Status.ACTIVE);

    Struct struct = mapper.toStruct(sample);
    EnumSample roundTripped = mapper.fromStruct(struct, EnumSample.class);

    assertThat(roundTripped.status()).isEqualTo(Status.ACTIVE);
  }

  @Test
  void toStruct_circularReference_shouldThrowHatchetMappingException() {
    Cyclical a = new Cyclical("a", null);
    Cyclical b = new Cyclical("b", a);
    a.setOther(b);

    assertThatThrownBy(() -> mapper.toStruct(a))
        .isInstanceOf(HatchetMappingException.class)
        .hasMessageContaining("circular");
  }

  @Test
  void toStruct_nullInput_shouldThrowHatchetMappingException() {
    assertThatThrownBy(() -> mapper.toStruct(null))
        .isInstanceOf(HatchetMappingException.class)
        .hasMessageContaining("null");
  }

  @Test
  void extractInputFromEnvelope_envelopeForm_shouldReturnInnerPojo() {
    String envelope =
        "{"
            + "\"input\": {\"tenantCode\": \"tenant-001\", \"docId\": 42, \"score\": 3.14, \"enabled\": true},"
            + "\"parents\": {},"
            + "\"triggers\": {\"filter_payload\": null},"
            + "\"overrides\": null,"
            + "\"user_data\": null,"
            + "\"triggered_by\": \"manual\""
            + "}";

    SampleInput input = mapper.extractInputFromEnvelope(envelope, SampleInput.class);

    assertThat(input).isEqualTo(new SampleInput("tenant-001", 42L, 3.14, true));
  }

  @Test
  void extractInputFromEnvelope_barePojoJson_shouldDeserializeDirectly() {
    String bare =
        "{\"tenantCode\": \"tenant-002\", \"docId\": 7, \"score\": 1.5, \"enabled\": false}";

    SampleInput input = mapper.extractInputFromEnvelope(bare, SampleInput.class);

    assertThat(input).isEqualTo(new SampleInput("tenant-002", 7L, 1.5, false));
  }

  @Test
  void extractInputFromEnvelope_envelopeInputNull_shouldThrowHatchetMappingException() {
    String envelope =
        "{\"input\": null, \"parents\": {}, \"triggers\": {}, \"triggered_by\": \"manual\"}";

    assertThatThrownBy(() -> mapper.extractInputFromEnvelope(envelope, SampleInput.class))
        .isInstanceOf(HatchetMappingException.class)
        .hasMessageContaining("envelope.input is null");
  }

  @Test
  void extractInputFromEnvelope_envelopeInputEmptyObject_shouldDeserializeWithDefaults() {
    String envelope = "{\"input\": {}, \"parents\": {}, \"triggered_by\": \"manual\"}";

    SampleInput input = mapper.extractInputFromEnvelope(envelope, SampleInput.class);

    assertThat(input.getTenantCode()).isNull();
    assertThat(input.getDocId()).isNull();
    assertThat(input.getScore()).isEqualTo(0.0);
    assertThat(input.isEnabled()).isFalse();
  }

  @Test
  void extractInputFromEnvelope_malformedJson_shouldThrowHatchetMappingException() {
    assertThatThrownBy(() -> mapper.extractInputFromEnvelope("{not json", SampleInput.class))
        .isInstanceOf(HatchetMappingException.class)
        .hasMessageContaining("envelope JSON parse failed");
  }

  @Test
  void extractInputFromEnvelope_nonObjectRoot_shouldThrowHatchetMappingException() {
    assertThatThrownBy(() -> mapper.extractInputFromEnvelope("[1, 2, 3]", SampleInput.class))
        .isInstanceOf(HatchetMappingException.class)
        .hasMessageContaining("envelope must be a JSON object");
  }

  @Test
  void extractInputFromEnvelope_nullJson_shouldThrowHatchetMappingException() {
    assertThatThrownBy(() -> mapper.extractInputFromEnvelope(null, SampleInput.class))
        .isInstanceOf(HatchetMappingException.class)
        .hasMessageContaining("null");
  }

  @Test
  void extractInputFromEnvelope_nullClazz_shouldThrowHatchetMappingException() {
    assertThatThrownBy(() -> mapper.extractInputFromEnvelope("{\"input\": {}}", null))
        .isInstanceOf(HatchetMappingException.class)
        .hasMessageContaining("null");
  }

  static final class SampleInput {
    private String tenantCode;
    private Long docId;
    private double score;
    private boolean enabled;

    public SampleInput() {}

    public SampleInput(String tenantCode, Long docId, double score, boolean enabled) {
      this.tenantCode = tenantCode;
      this.docId = docId;
      this.score = score;
      this.enabled = enabled;
    }

    public String getTenantCode() {
      return tenantCode;
    }

    public Long getDocId() {
      return docId;
    }

    public double getScore() {
      return score;
    }

    public boolean isEnabled() {
      return enabled;
    }

    public void setTenantCode(String tenantCode) {
      this.tenantCode = tenantCode;
    }

    public void setDocId(Long docId) {
      this.docId = docId;
    }

    public void setScore(double score) {
      this.score = score;
    }

    public void setEnabled(boolean enabled) {
      this.enabled = enabled;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) return true;
      if (!(o instanceof SampleInput that)) return false;
      return Double.compare(that.score, score) == 0
          && enabled == that.enabled
          && java.util.Objects.equals(tenantCode, that.tenantCode)
          && java.util.Objects.equals(docId, that.docId);
    }

    @Override
    public int hashCode() {
      return java.util.Objects.hash(tenantCode, docId, score, enabled);
    }
  }

  record Address(String city, String district) {}

  record Person(String name, int age, Address address) {}

  record CollectionSample(List<String> tags, Map<String, Integer> scores) {}

  enum Status {
    ACTIVE,
    INACTIVE
  }

  record EnumSample(Status status) {}

  static final class Cyclical {
    private final String name;
    private Cyclical other;

    Cyclical(String name, Cyclical other) {
      this.name = name;
      this.other = other;
    }

    public String getName() {
      return name;
    }

    public Cyclical getOther() {
      return other;
    }

    public void setOther(Cyclical other) {
      this.other = other;
    }
  }
}
