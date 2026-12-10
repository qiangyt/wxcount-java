/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.hatchet.v1.workflows.V1WorkflowsProto.RunStatus;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HatchetRunStatusEvictedTest {

  @Nested
  class EvictedMapping {

    @Test
    void fromProto_evicted_returnsEvictedEnum() {
      HatchetRunStatus status = HatchetRunStatus.fromProto(RunStatus.EVICTED);

      assertThat(status).isEqualTo(HatchetRunStatus.EVICTED);
    }

    @Test
    void evicted_enumValueExists() {
      assertThat(HatchetRunStatus.valueOf("EVICTED")).isEqualTo(HatchetRunStatus.EVICTED);
    }

    @Test
    void evicted_coexistsWithExistingStatuses() {
      assertThat(HatchetRunStatus.fromProto(RunStatus.QUEUED)).isEqualTo(HatchetRunStatus.QUEUED);
      assertThat(HatchetRunStatus.fromProto(RunStatus.RUNNING)).isEqualTo(HatchetRunStatus.RUNNING);
      assertThat(HatchetRunStatus.fromProto(RunStatus.COMPLETED))
          .isEqualTo(HatchetRunStatus.COMPLETED);
      assertThat(HatchetRunStatus.fromProto(RunStatus.FAILED)).isEqualTo(HatchetRunStatus.FAILED);
      assertThat(HatchetRunStatus.fromProto(RunStatus.CANCELLED))
          .isEqualTo(HatchetRunStatus.CANCELLED);
      assertThat(HatchetRunStatus.fromProto(RunStatus.EVICTED)).isEqualTo(HatchetRunStatus.EVICTED);
    }
  }

  @Nested
  class UnrecognizedContract {

    @Test
    void fromProto_unrecognized_stillThrows() {
      assertThatThrownBy(() -> HatchetRunStatus.fromProto(RunStatus.UNRECOGNIZED))
          .isInstanceOf(HatchetStateException.class)
          .hasMessageContaining("unsupported proto RunStatus: UNRECOGNIZED");
    }

    @Test
    void fromProto_null_throws() {
      assertThatThrownBy(() -> HatchetRunStatus.fromProto(null))
          .isInstanceOf(HatchetStateException.class)
          .hasMessageContaining("proto RunStatus must not be null");
    }
  }
}
