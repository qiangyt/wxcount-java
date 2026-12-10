/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.NonDeterminismException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("NonDeterminismDetector")
class NonDeterminismDetectorTest {

  private NonDeterminismDetector detector;

  @BeforeEach
  void setUp() {
    detector = new NonDeterminismDetector();
  }

  @Nested
  @DisplayName("startRecording + record: the recording phase")
  class RecordingPhaseTest {

    @Test
    @DisplayName("startRecording clears existing records")
    void startRecordingClearsExisting() {
      detector.record("sleep", "5m");
      detector.record("wait", "event1");
      detector.startRecording();

      List<NonDeterminismDetector.DurableCallRecord> emptyCurrent = List.of();
      assertThatCodeDoesNotThrow(() -> detector.verify("task-1", 2, emptyCurrent));
    }

    @Test
    @DisplayName("record adds call to sequence when recording is active")
    void recordAddsWhenActive() {
      detector.record("sleep", "5m");
      detector.record("wait", "event1");

      List<NonDeterminismDetector.DurableCallRecord> matchingCurrent =
          List.of(
              new NonDeterminismDetector.DurableCallRecord("sleep", "5m"),
              new NonDeterminismDetector.DurableCallRecord("wait", "event1"));

      assertThatCodeDoesNotThrow(() -> detector.verify("task-1", 2, matchingCurrent));
    }

    @Test
    @DisplayName("record does not add when recording is inactive after verify")
    void recordDoesNotAddAfterVerify() {
      detector.record("sleep", "5m");

      List<NonDeterminismDetector.DurableCallRecord> current =
          List.of(new NonDeterminismDetector.DurableCallRecord("sleep", "5m"));
      detector.verify(
          "task-1", 1, current);

      detector.record("spawn", "child-1");

      List<NonDeterminismDetector.DurableCallRecord> expected =
          List.of(new NonDeterminismDetector.DurableCallRecord("sleep", "5m"));
      assertThatCodeDoesNotThrow(() -> detector.verify("task-2", 2, expected));
    }
  }

  @Nested
  @DisplayName("verify: the verification phase")
  class VerificationPhaseTest {

    @Test
    @DisplayName("invocationCount <= 1 skips verification")
    void invocationCountOneSkipsVerification() {
      detector.record("sleep", "5m");
      detector.record("wait", "event1");

      List<NonDeterminismDetector.DurableCallRecord> differentCurrent =
          List.of(new NonDeterminismDetector.DurableCallRecord("spawn", "child-1"));

      assertThatCodeDoesNotThrow(() -> detector.verify("task-1", 1, differentCurrent));
    }

    @Test
    @DisplayName("matching records pass verification")
    void matchingRecordsPass() {
      detector.record("sleep", "5m");
      detector.record("wait", "event1");

      List<NonDeterminismDetector.DurableCallRecord> current =
          List.of(
              new NonDeterminismDetector.DurableCallRecord("sleep", "5m"),
              new NonDeterminismDetector.DurableCallRecord("wait", "event1"));

      assertThatCodeDoesNotThrow(() -> detector.verify("task-1", 2, current));
    }

    @Test
    @DisplayName("different records throw NonDeterminismException")
    void differentRecordsThrow() {
      detector.record("sleep", "5m");
      detector.record("wait", "event1");

      List<NonDeterminismDetector.DurableCallRecord> current =
          List.of(
              new NonDeterminismDetector.DurableCallRecord("sleep", "10m"),
              new NonDeterminismDetector.DurableCallRecord("wait", "event1"));

      assertThatThrownBy(() -> detector.verify("task-1", 2, current))
          .isInstanceOf(NonDeterminismException.class);
    }

    @Test
    @DisplayName("missing records throw NonDeterminismException")
    void missingRecordsThrow() {
      detector.record("sleep", "5m");
      detector.record("wait", "event1");

      List<NonDeterminismDetector.DurableCallRecord> current =
          List.of(new NonDeterminismDetector.DurableCallRecord("sleep", "5m"));

      assertThatThrownBy(() -> detector.verify("task-1", 2, current))
          .isInstanceOf(NonDeterminismException.class);
    }

    @Test
    @DisplayName("extra records throw NonDeterminismException")
    void extraRecordsThrow() {
      detector.record("sleep", "5m");

      List<NonDeterminismDetector.DurableCallRecord> current =
          List.of(
              new NonDeterminismDetector.DurableCallRecord("sleep", "5m"),
              new NonDeterminismDetector.DurableCallRecord("wait", "event1"));

      assertThatThrownBy(() -> detector.verify("task-1", 2, current))
          .isInstanceOf(NonDeterminismException.class);
    }

    @Test
    @DisplayName("empty first execution passes only empty current records")
    void emptyFirstExecutionPassesOnlyEmptyCurrent() {

      List<NonDeterminismDetector.DurableCallRecord> emptyCurrent = List.of();
      assertThatCodeDoesNotThrow(() -> detector.verify("task-1", 2, emptyCurrent));

      List<NonDeterminismDetector.DurableCallRecord> nonEmptyCurrent =
          List.of(new NonDeterminismDetector.DurableCallRecord("anything", "anyargs"));
      assertThatThrownBy(() -> detector.verify("task-2", 2, nonEmptyCurrent))
          .isInstanceOf(NonDeterminismException.class);
    }
  }

  @Nested
  @DisplayName("NonDeterminismException: the exception message")
  class ExceptionInfoTest {

    @Test
    @DisplayName("exception contains taskExternalId and invocationCount")
    void exceptionContainsContext() {
      detector.record("sleep", "5m");

      List<NonDeterminismDetector.DurableCallRecord> current =
          List.of(new NonDeterminismDetector.DurableCallRecord("wait", "event1"));

      assertThatThrownBy(() -> detector.verify("my-task-42", 3, current))
          .isInstanceOf(NonDeterminismException.class)
          .hasMessageContaining("my-task-42")
          .hasMessageContaining("3");
    }

    @Test
    @DisplayName("exception contains diff description")
    void exceptionContainsDiff() {
      detector.record("sleep", "5m");

      List<NonDeterminismDetector.DurableCallRecord> current =
          List.of(new NonDeterminismDetector.DurableCallRecord("wait", "event1"));

      assertThatThrownBy(() -> detector.verify("task-1", 2, current))
          .isInstanceOf(NonDeterminismException.class)
          .hasMessageContaining("~");
    }
  }

  @Nested
  @DisplayName("DurableCallRecord: the record class")
  class DurableCallRecordTest {

    @Test
    @DisplayName("record equality works correctly")
    void equalityWorks() {
      NonDeterminismDetector.DurableCallRecord r1 =
          new NonDeterminismDetector.DurableCallRecord("sleep", "5m");
      NonDeterminismDetector.DurableCallRecord r2 =
          new NonDeterminismDetector.DurableCallRecord("sleep", "5m");
      NonDeterminismDetector.DurableCallRecord r3 =
          new NonDeterminismDetector.DurableCallRecord("sleep", "10m");

      assertThat(r1).isEqualTo(r2);
      assertThat(r1).isNotEqualTo(r3);
    }

    @Test
    @DisplayName("record hashCode works correctly")
    void hashCodeWorks() {
      NonDeterminismDetector.DurableCallRecord r1 =
          new NonDeterminismDetector.DurableCallRecord("sleep", "5m");
      NonDeterminismDetector.DurableCallRecord r2 =
          new NonDeterminismDetector.DurableCallRecord("sleep", "5m");

      assertThat(r1.hashCode()).isEqualTo(r2.hashCode());
    }

    @Test
    @DisplayName("record can be used in List operations")
    void listOperations() {
      List<NonDeterminismDetector.DurableCallRecord> records = new ArrayList<>();
      records.add(new NonDeterminismDetector.DurableCallRecord("sleep", "5m"));
      records.add(new NonDeterminismDetector.DurableCallRecord("wait", "event1"));

      assertThat(records).hasSize(2);
      assertThat(records.get(0).type()).isEqualTo("sleep");
      assertThat(records.get(0).keyArgs()).isEqualTo("5m");
    }
  }

  private void assertThatCodeDoesNotThrow(Runnable action) {
    try {
      action.run();
    } catch (Exception e) {
      throw new AssertionError("Expected no exception", e);
    }
  }
}
