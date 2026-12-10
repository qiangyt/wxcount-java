/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import com.wxcount.common.exception.InternalErrorException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collections;
import java.util.List;

public final class HatchetChildAggregateException extends InternalErrorException {

  private static final long serialVersionUID = 1L;

  private final List<Object> successes;

  @SuppressFBWarnings("SE_BAD_FIELD")
  private final List<ChildFailure> failures;

  public record ChildFailure(
      int inputIndex, String workflowRunId, String errorMessage, Throwable cause) {}

  public HatchetChildAggregateException(
      String message, List<?> successes, List<ChildFailure> failures) {
    super(HatchetErrorCode.STATE_INVALID, message);
    if (successes == null) {
      throw new HatchetArgumentException("successes must not be null");
    }
    if (failures == null) {
      throw new HatchetArgumentException("failures must not be null");
    }
    this.successes = Collections.unmodifiableList(List.copyOf(successes));
    this.failures = Collections.unmodifiableList(List.copyOf(failures));
  }

  @SuppressWarnings("unchecked")
  public <T> List<T> successes() {
    return (List<T>) successes;
  }

  public List<ChildFailure> failures() {
    return failures;
  }
}
