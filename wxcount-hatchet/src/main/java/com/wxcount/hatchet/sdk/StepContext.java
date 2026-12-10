/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class StepContext {

  private final Action action;
  private final PojoStructMapper mapper;
  private final Map<String, String> overrides;
  private final Map<String, String> parents;
  private final int childIndex;

  public StepContext(
      Action action,
      PojoStructMapper mapper,
      Map<String, String> initialOverrides,
      Map<String, String> initialParents) {
    this(action, mapper, initialOverrides, initialParents, 0);
  }

  public StepContext(
      Action action,
      PojoStructMapper mapper,
      Map<String, String> initialOverrides,
      Map<String, String> initialParents,
      int childIndex) {
    if (action == null) {
      throw new HatchetArgumentException("action must not be null");
    }
    if (mapper == null) {
      throw new HatchetArgumentException("mapper must not be null");
    }
    if (initialOverrides == null) {
      throw new HatchetArgumentException("initialOverrides must not be null");
    }
    if (initialParents == null) {
      throw new HatchetArgumentException("initialParents must not be null");
    }
    this.action = action;
    this.mapper = mapper;
    this.overrides = new HashMap<>(initialOverrides);
    this.parents = new HashMap<>(initialParents);
    this.childIndex = childIndex;
  }

  public String actionId() {
    return action.actionId();
  }

  public String runId() {
    return action.workflowRunId();
  }

  public String taskRunExternalId() {
    return action.taskRunExternalId();
  }

  public String actionPayload() {
    return action.actionPayload();
  }

  public <T> T input(Class<T> clazz) {
    if (clazz == null) {
      throw new HatchetArgumentException("clazz must not be null");
    }
    String payload = action.actionPayload();
    if (payload == null || payload.isBlank()) {
      throw new HatchetMappingException(
          "action.actionPayload is empty (actionId="
              + action.actionId()
              + ", runId="
              + action.workflowRunId()
              + ")");
    }
    return mapper.extractInputFromEnvelope(payload, clazz);
  }

  public void set(String key, Object value) {
    if (key == null || key.isBlank()) {
      throw new HatchetArgumentException("key must not be null or blank");
    }
    String json = mapper.toJson(value);
    if (log.isDebugEnabled()) {
      log.debug("Setting override: key={}, taskRun={}", key, action.taskRunExternalId());
    }
    overrides.put(key, json);
  }

  public <T> T taskOutput(String parentReadableId, Class<T> clazz) {
    if (parentReadableId == null || parentReadableId.isBlank()) {
      throw new HatchetArgumentException("parentReadableId must not be null or blank");
    }
    if (clazz == null) {
      throw new HatchetArgumentException("clazz must not be null");
    }
    String json = parents.get(parentReadableId);
    if (json == null) {
      throw new HatchetStateException(
          HatchetErrorCode.PARENT_OUTPUT_MISSING,
          "no parent step output for parentReadableId: '"
              + parentReadableId
              + "' (taskRun="
              + action.taskRunExternalId()
              + ", availableSteps="
              + parents.keySet()
              + ")");
    }
    return mapper.fromJson(json, clazz);
  }

  public <T> T parentOutput(Class<T> clazz) {
    if (clazz == null) {
      throw new HatchetArgumentException("clazz must not be null");
    }
    if (parents.isEmpty()) {
      throw new HatchetStateException(
          HatchetErrorCode.PARENT_OUTPUT_MISSING,
          "no parent step output available (actionId="
              + action.actionId()
              + ", runId="
              + action.workflowRunId()
              + ")");
    }

    if (parents.size() == 1) {
      String json = parents.values().iterator().next();
      return mapper.fromJson(json, clazz);
    }

    throw new HatchetArgumentException(
        "multiple parent outputs available (actionId="
            + action.actionId()
            + ", runId="
            + action.workflowRunId()
            + ", availableSteps="
            + parents.keySet()
            + "); use taskOutput(parentReadableId, clazz) to disambiguate");
  }

  public <I, O> O spawnChild(Class<?> childWorkflowClass, I input, Class<O> outputClass) {
    throw new HatchetStateException(
        "Hatchet officially recommends spawning children only from durable tasks for exactly-once semantics; "
            + "use DurableContext.spawnChild() instead of StepContext.spawnChild()");
  }

  public void refreshTimeout(Duration duration) {
    if (duration == null) {
      throw new HatchetArgumentException("duration must not be null");
    }
    if (duration.isNegative() || duration.isZero()) {
      throw new HatchetArgumentException("duration must be positive but got " + duration);
    }

    if (log.isDebugEnabled()) {
      log.debug(
          "refreshTimeout called with {} for taskRun={}", duration, action.taskRunExternalId());
    }
  }

  public void releaseSlot() {

    if (log.isDebugEnabled()) {
      log.debug("releaseSlot called for taskRun={}", action.taskRunExternalId());
    }
  }

  public int childIndex() {
    return childIndex;
  }
}
