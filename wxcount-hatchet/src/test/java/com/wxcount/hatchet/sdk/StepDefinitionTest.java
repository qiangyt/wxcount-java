/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StepDefinitionTest {

  @Test
  void shouldHoldParentsFromCanonicalConstructor() {
    StepDefinition def = new StepDefinition("wf:stepB", 2, null, List.of("stepA", "stepX"));

    assertThat(def.parents()).containsExactly("stepA", "stepX");
  }

  @Test
  void shouldReturnImmutableCopyOfParents() {
    List<String> mutable = new ArrayList<>(List.of("stepA"));
    StepDefinition def = new StepDefinition("wf:stepB", 1, null, mutable);

    assertThatThrownBy(() -> def.parents().add("stepC"))
        .isInstanceOf(UnsupportedOperationException.class);

    mutable.add("mutatedAfterConstruction");
    assertThat(def.parents()).containsExactly("stepA");
  }

  @Test
  void shouldDefaultNullParentsToEmptyList() {
    StepDefinition def = new StepDefinition("wf:stepA", 0, null, null);

    assertThat(def.parents()).isEmpty();
  }

  @Test
  void shouldDefaultParentsToEmptyForThreeArgConstructor() {
    StepDefinition def = new StepDefinition("wf:stepA", 0, null);

    assertThat(def.parents()).isEmpty();
  }

  @Test
  void shouldHoldConditionsFromCanonicalConstructor() {
    List<MatchCondition> conditions = List.of(new MatchCondition.SleepCondition("10m", "g1"));
    StepDefinition def =
        new StepDefinition("wf:stepA", 1, null, List.of(), "stepA", false, conditions);

    assertThat(def.conditions()).hasSize(1);
    assertThat(def.conditions().get(0)).isInstanceOf(MatchCondition.SleepCondition.class);
  }

  @Test
  void shouldReturnImmutableCopyOfConditions() {
    List<MatchCondition> mutable = new ArrayList<>();
    mutable.add(new MatchCondition.SleepCondition("5m", ""));
    StepDefinition def =
        new StepDefinition("wf:stepA", 1, null, List.of(), "stepA", false, mutable);

    assertThatThrownBy(() -> def.conditions().add(new MatchCondition.SleepCondition("10m", "")))
        .isInstanceOf(UnsupportedOperationException.class);

    mutable.add(new MatchCondition.UserEventCondition("ev", "", ""));
    assertThat(def.conditions()).hasSize(1);
  }

  @Test
  void shouldDefaultNullConditionsToEmptyList() {
    StepDefinition def = new StepDefinition("wf:stepA", 1, null, List.of(), "stepA", false, null);

    assertThat(def.conditions()).isEmpty();
  }

  @Test
  void shouldDefaultConditionsToEmptyForSixArgConstructor() {
    StepDefinition def = new StepDefinition("wf:stepA", 1, null, List.of(), "stepA", false);

    assertThat(def.conditions()).isEmpty();
  }

  @Test
  void shouldDefaultConditionsToEmptyForFiveArgConstructor() {
    StepDefinition def = new StepDefinition("wf:stepA", 1, null, List.of(), "stepA");

    assertThat(def.conditions()).isEmpty();
  }

  @Test
  void shouldDefaultConditionsToEmptyForFourArgConstructor() {
    StepDefinition def = new StepDefinition("wf:stepA", 1, null, List.of());

    assertThat(def.conditions()).isEmpty();
  }

  @Test
  void shouldDefaultConditionsToEmptyForThreeArgConstructor() {
    StepDefinition def = new StepDefinition("wf:stepA", 1, null);

    assertThat(def.conditions()).isEmpty();
  }

  @Test
  void shouldDefaultConditionsToEmptyForTwoArgConstructor() {
    StepDefinition def = new StepDefinition("wf:stepA", 0);

    assertThat(def.conditions()).isEmpty();
  }
}
