/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("devtools")
@Component
@Workflow(name = DagPipelineSample.WORKFLOW_NAME, version = "v1.0.0")
@Slf4j
public class DagPipelineSample {

  public static final String WORKFLOW_NAME = "sample-dag-pipeline";

  public static final String WORKFLOW_VERSION = "v1.0.0";

  public static final String EXTRACT_ACTION_ID = "sample-dag:extract";

  public static final String CLASSIFY_ACTION_ID = "sample-dag:classify";

  public static final String SUMMARIZE_ACTION_ID = "sample-dag:summarize";

  public static final String FORMAT_ACTION_ID = "sample-dag:format";

  public static final String EXTRACT_READABLE_ID = "extract";

  public static final String CLASSIFY_READABLE_ID = "classify";

  public static final String SUMMARIZE_READABLE_ID = "summarize";

  public static final String FORMAT_READABLE_ID = "format";

  private static final Map<String, FormattedOutput> RESULTS = new ConcurrentHashMap<>();

  public static Optional<FormattedOutput> getResult(String runId) {
    if (runId == null || runId.isBlank()) {
      return Optional.empty();
    }
    return Optional.ofNullable(RESULTS.get(runId));
  }

  public static void clearResult(String runId) {
    if (runId != null) {
      RESULTS.remove(runId);
    }
  }

  @Step(actionId = EXTRACT_ACTION_ID, order = 1, readableId = EXTRACT_READABLE_ID)
  public Extracted extract(StepContext ctx) {
    DagPipelineInput input = ctx.input(DagPipelineInput.class);
    List<String> tokens =
        input.rawText().isBlank()
            ? List.of()
            : Arrays.stream(input.rawText().split("\\s+")).filter(s -> !s.isEmpty()).toList();
    Extracted extracted = new Extracted(input.tenantCode(), tokens, tokens.size(), Instant.now());
    log.info(
        "dag extract done: actionId={} runId={} tenant={} tokenCount={}",
        ctx.actionId(),
        ctx.runId(),
        extracted.tenantCode(),
        extracted.tokenCount());
    return extracted;
  }

  @Step(
      actionId = CLASSIFY_ACTION_ID,
      order = 2,
      parents = {EXTRACT_READABLE_ID},
      readableId = CLASSIFY_READABLE_ID)
  public ClassifyResult classify(StepContext ctx) {
    Extracted extracted = ctx.taskOutput(EXTRACT_READABLE_ID, Extracted.class);
    int tokenCount = extracted.tokenCount();
    String bucket = tokenCount < 8 ? "short" : tokenCount < 32 ? "medium" : "long";
    ClassifyResult result = new ClassifyResult(extracted.tenantCode(), bucket, tokenCount);
    log.info(
        "dag classify done: actionId={} runId={} tenant={} bucket={}",
        ctx.actionId(),
        ctx.runId(),
        result.tenantCode(),
        result.bucket());
    return result;
  }

  @Step(
      actionId = SUMMARIZE_ACTION_ID,
      order = 3,
      parents = {EXTRACT_READABLE_ID},
      readableId = SUMMARIZE_READABLE_ID)
  public SummarizeResult summarize(StepContext ctx) {
    Extracted extracted = ctx.taskOutput(EXTRACT_READABLE_ID, Extracted.class);
    String head = extracted.tokens().isEmpty() ? "(empty)" : extracted.tokens().get(0);
    SummarizeResult result =
        new SummarizeResult(extracted.tenantCode(), head, extracted.tokenCount());
    log.info(
        "dag summarize done: actionId={} runId={} tenant={} head={}",
        ctx.actionId(),
        ctx.runId(),
        result.tenantCode(),
        result.head());
    return result;
  }

  @Step(
      actionId = FORMAT_ACTION_ID,
      order = 4,
      parents = {CLASSIFY_READABLE_ID, SUMMARIZE_READABLE_ID},
      readableId = FORMAT_READABLE_ID)
  public FormattedOutput format(StepContext ctx) {
    ClassifyResult classified = ctx.taskOutput(CLASSIFY_READABLE_ID, ClassifyResult.class);
    SummarizeResult summarized = ctx.taskOutput(SUMMARIZE_READABLE_ID, SummarizeResult.class);
    FormattedOutput output =
        new FormattedOutput(
            classified.tenantCode(),
            classified.tokenCount(),
            classified.bucket(),
            summarized.head(),
            "tenant="
                + classified.tenantCode()
                + " bucket="
                + classified.bucket()
                + " head="
                + summarized.head());
    RESULTS.put(ctx.runId(), output);
    log.info(
        "dag format done: actionId={} runId={} tenant={} summary={}",
        ctx.actionId(),
        ctx.runId(),
        output.tenantCode(),
        output.summary());
    return output;
  }

  public record DagPipelineInput(String tenantCode, String rawText) {

    public DagPipelineInput {
      if (tenantCode == null) {
        throw new HatchetArgumentException("tenantCode must not be null");
      }
      if (rawText == null) {
        rawText = "";
      }
    }
  }

  public record Extracted(
      String tenantCode, List<String> tokens, int tokenCount, Instant extractedAt) {

    public Extracted {
      if (tenantCode == null) {
        throw new HatchetArgumentException("tenantCode must not be null");
      }
      tokens = tokens == null ? List.of() : List.copyOf(tokens);
      extractedAt = extractedAt == null ? Instant.EPOCH : extractedAt;
    }
  }

  public record ClassifyResult(String tenantCode, String bucket, int tokenCount) {

    public ClassifyResult {
      if (tenantCode == null) {
        throw new HatchetArgumentException("tenantCode must not be null");
      }
      if (bucket == null) {
        bucket = "";
      }
    }
  }

  public record SummarizeResult(String tenantCode, String head, int tokenCount) {

    public SummarizeResult {
      if (tenantCode == null) {
        throw new HatchetArgumentException("tenantCode must not be null");
      }
      if (head == null) {
        head = "";
      }
    }
  }

  public record FormattedOutput(
      String tenantCode, int tokenCount, String bucket, String head, String summary) {

    public FormattedOutput {
      if (tenantCode == null) {
        throw new HatchetArgumentException("tenantCode must not be null");
      }
      if (bucket == null) {
        bucket = "";
      }
      if (head == null) {
        head = "";
      }
      if (summary == null) {
        summary = "";
      }
    }
  }
}
