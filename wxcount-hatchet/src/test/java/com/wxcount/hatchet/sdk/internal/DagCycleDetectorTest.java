/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.StepDefinition;
import com.wxcount.hatchet.sdk.StepPolicy;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DagCycleDetectorTest {

  @Test
  void detectCycle_dagWithSharedRoot_shouldReturnNull() {
    List<StepDefinition> steps =
        List.of(step("root", 1), step("A", 2, "root"), step("B", 3, "root"));

    assertThat(DagCycleDetector.detectCycle(steps)).isNull();
  }

  @Test
  void detectCycle_chainDag_shouldReturnNull() {
    List<StepDefinition> steps = List.of(step("A", 1), step("B", 2, "A"), step("C", 3, "B"));

    assertThat(DagCycleDetector.detectCycle(steps)).isNull();
  }

  @Test
  void detectCycle_singleRoot_shouldReturnNull() {
    List<StepDefinition> steps = List.of(step("root", 1));

    assertThat(DagCycleDetector.detectCycle(steps)).isNull();
  }

  @Test
  void detectCycle_emptySteps_shouldReturnNull() {
    List<StepDefinition> steps = List.of();

    assertThat(DagCycleDetector.detectCycle(steps)).isNull();
  }

  @Test
  void detectCycle_simpleTwoNodeCycle_shouldReturnClosedPath() {
    List<StepDefinition> steps = List.of(step("A", 1, "B"), step("B", 2, "A"));

    String cycle = DagCycleDetector.detectCycle(steps);

    assertThat(cycle).isNotNull();
    assertThat(cycle).contains("A");
    assertThat(cycle).contains("B");
    assertThat(cycle).startsWith("A").endsWith("A");
  }

  @Test
  void detectCycle_fourNodeCycle_shouldReturnClosedPathWithAllNodes() {
    List<StepDefinition> steps =
        List.of(step("A", 1, "D"), step("B", 2, "A"), step("C", 3, "B"), step("D", 4, "C"));

    String cycle = DagCycleDetector.detectCycle(steps);

    assertThat(cycle).isNotNull();
    assertThat(cycle).contains("A");
    assertThat(cycle).contains("B");
    assertThat(cycle).contains("C");
    assertThat(cycle).contains("D");
    String first = cycle.split(" → ")[0];
    assertThat(cycle).startsWith(first).endsWith(first);
  }

  @Test
  void detectCycle_selfLoop_shouldReturnClosedPath() {
    List<StepDefinition> steps = List.of(step("A", 1, "A"));

    String cycle = DagCycleDetector.detectCycle(steps);

    assertThat(cycle).isNotNull();
    assertThat(cycle).startsWith("A").endsWith("A");
  }

  private static StepDefinition step(String readableId, int order) {
    return new StepDefinition(readableId, order, new StepPolicy(null, null, null, null), List.of());
  }

  private static StepDefinition step(String readableId, int order, String... parents) {
    return new StepDefinition(
        readableId, order, new StepPolicy(null, null, null, null), List.of(parents));
  }
}
