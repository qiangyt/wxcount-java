/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.hatchet.sdk.internal.ChildSpawner;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@SuppressWarnings("PMD.TooManyMethods")
public final class DurableContext {

  private final StepContext stepContext;
  private final DurableWaitChannel channel;
  private final boolean replaying;
  private final ChildSpawner childSpawner;
  private int spawnSequence;

  public DurableContext(StepContext stepContext, DurableWaitChannel channel, boolean replaying) {
    this(stepContext, channel, replaying, null);
  }

  public DurableContext(
      StepContext stepContext,
      DurableWaitChannel channel,
      boolean replaying,
      ChildSpawner childSpawner) {
    if (stepContext == null) {
      throw new HatchetArgumentException("stepContext must not be null");
    }
    if (channel == null) {
      throw new HatchetArgumentException("channel must not be null");
    }
    this.stepContext = stepContext;
    this.channel = channel;
    this.replaying = replaying;
    this.childSpawner = childSpawner;
  }

  public String actionId() {
    return stepContext.actionId();
  }

  public String runId() {
    return stepContext.runId();
  }

  public String taskRunExternalId() {
    return stepContext.taskRunExternalId();
  }

  public String actionPayload() {
    return stepContext.actionPayload();
  }

  public <T> T input(Class<T> clazz) {
    return stepContext.input(clazz);
  }

  public void set(String key, Object value) {
    stepContext.set(key, value);
  }

  public <T> T taskOutput(String parentReadableId, Class<T> clazz) {
    return stepContext.taskOutput(parentReadableId, clazz);
  }

  public <T> T parentOutput(Class<T> clazz) {
    return stepContext.parentOutput(clazz);
  }

  public void sleepFor(Duration duration) {
    if (duration == null) {
      throw new HatchetArgumentException("duration must not be null");
    }
    if (duration.isNegative() || duration.isZero()) {
      throw new HatchetArgumentException("duration must be positive but got " + duration);
    }
    channel.waitFor(List.of(WaitCondition.sleepFor(duration)));
  }

  public void sleepUntil(Instant deadline) {
    if (deadline == null) {
      throw new HatchetArgumentException("deadline must not be null");
    }
    channel.waitFor(List.of(WaitCondition.sleep(deadline)));
  }

  public String waitForEvent(String eventKey) {
    if (eventKey == null || eventKey.isBlank()) {
      throw new HatchetArgumentException("eventKey must not be null or blank");
    }
    WaitResult result = channel.waitFor(List.of(WaitCondition.event(eventKey)));
    return result.payload();
  }

  public <T> T waitForEvent(String eventKey, Class<T> clazz) {
    if (clazz == null) {
      throw new HatchetArgumentException("clazz must not be null");
    }
    if (clazz.isPrimitive()) {
      throw new HatchetArgumentException(
          "clazz must not be a primitive type ("
              + clazz.getName()
              + "); use boxed type (e.g., Integer instead of int)");
    }
    String payload = waitForEvent(eventKey);
    if (payload == null) {
      return null;
    }
    return new PojoStructMapper().fromJson(payload, clazz);
  }

  public OrGroupBuilder or() {
    return new OrGroupBuilder(channel);
  }

  public boolean isReplaying() {
    return replaying;
  }

  @SuppressWarnings("PMD.CyclomaticComplexity")
  public <T> T eventPayload(WaitResult result, Class<T> clazz) {
    if (result == null) {
      throw new HatchetArgumentException("result must not be null");
    }
    if (clazz == null) {
      throw new HatchetArgumentException("clazz must not be null");
    }
    if (clazz.isPrimitive()) {
      throw new HatchetArgumentException(
          "clazz must not be a primitive type ("
              + clazz.getName()
              + "); use boxed type (e.g., Integer instead of int)");
    }
    if (result.type() != WaitResult.Type.EVENT) {
      throw new HatchetArgumentException("result.type() must be EVENT but was " + result.type());
    }
    String payload = result.payload();
    if (payload == null) {
      return null;
    }
    return new PojoStructMapper().fromJson(payload, clazz);
  }

  public <I, O> O spawnChild(Class<?> childWorkflowClass, I input, Class<O> outputClass) {
    if (childSpawner == null) {
      throw new HatchetStateException(
          "durable environment not configured for spawning children; "
              + "ChildSpawner was not provided to DurableContext constructor");
    }
    int seq = spawnSequence;
    spawnSequence++;
    return childSpawner.spawnChild(
        childWorkflowClass,
        input,
        outputClass,
        stepContext.runId(),
        stepContext.taskRunExternalId(),
        seq);
  }

  public <I, O> List<O> runMany(Class<?> childWorkflowClass, List<I> inputs, Class<O> outputClass) {
    if (childSpawner == null) {
      throw new HatchetStateException(
          "durable environment not configured for spawning children; "
              + "ChildSpawner was not provided to DurableContext constructor");
    }
    return childSpawner.runMany(
        childWorkflowClass,
        inputs,
        outputClass,
        stepContext.runId(),
        stepContext.taskRunExternalId());
  }
}
