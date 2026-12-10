/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.Backoff;
import com.wxcount.hatchet.sdk.Concurrency;
import com.wxcount.hatchet.sdk.ConcurrencyStrategy;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.Priority;
import com.wxcount.hatchet.sdk.RateLimit;
import com.wxcount.hatchet.sdk.RetryPolicy;
import com.wxcount.hatchet.sdk.StepPolicy;
import com.wxcount.hatchet.sdk.Timeout;
import com.wxcount.hatchet.sdk.WorkflowPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("PolicyTranslator")
class PolicyTranslatorTest {

  @Nested
  @DisplayName("translateKey: SpEL→CEL key translation")
  class TranslateKeyTest {

    @Test
    @DisplayName("${input.name} → input.name")
    void simpleInputField() {
      assertThat(PolicyTranslator.translateKey("${input.name}")).isEqualTo("input.name");
    }

    @Test
    @DisplayName("${input.user.email} → input.user.email")
    void nestedInputField() {
      assertThat(PolicyTranslator.translateKey("${input.user.email}"))
          .isEqualTo("input.user.email");
    }

    @Test
    @DisplayName("null → empty string")
    void nullInput() {
      assertThat(PolicyTranslator.translateKey(null)).isEmpty();
    }

    @Test
    @DisplayName("blank string → empty string")
    void blankInput() {
      assertThat(PolicyTranslator.translateKey("   ")).isEmpty();
    }

    @Test
    @DisplayName("empty string → empty string")
    void emptyInput() {
      assertThat(PolicyTranslator.translateKey("")).isEmpty();
    }

    @Test
    @DisplayName("unsupported expression throws IllegalArgumentException")
    void unsupportedExpression() {
      assertThatThrownBy(() -> PolicyTranslator.translateKey("${output.value}"))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("unsupported SpEL key expression");
    }

    @Test
    @DisplayName("complex expression throws IllegalArgumentException")
    void complexExpression() {
      assertThatThrownBy(() -> PolicyTranslator.translateKey("#{input.name + 'suffix'}"))
          .isInstanceOf(HatchetArgumentException.class);
    }
  }

  @Nested
  @DisplayName("parseDurationSeconds: Go duration string parsing")
  class ParseDurationSecondsTest {

    @Test
    @DisplayName("30s → 30 seconds")
    void seconds() {
      assertThat(PolicyTranslator.parseDurationSeconds("30s")).isEqualTo(30);
    }

    @Test
    @DisplayName("5m → 300 seconds")
    void minutes() {
      assertThat(PolicyTranslator.parseDurationSeconds("5m")).isEqualTo(300);
    }

    @Test
    @DisplayName("1h → 3600 seconds")
    void hours() {
      assertThat(PolicyTranslator.parseDurationSeconds("1h")).isEqualTo(3600);
    }

    @Test
    @DisplayName("2d → 172800 seconds")
    void days() {
      assertThat(PolicyTranslator.parseDurationSeconds("2d")).isEqualTo(172800);
    }

    @Test
    @DisplayName("PT5S (ISO 8601) → 5 seconds")
    void iso8601Duration() {
      assertThat(PolicyTranslator.parseDurationSeconds("PT5S")).isEqualTo(5);
    }

    @Test
    @DisplayName("PT1H30M (ISO 8601) → 90 minutes = 5400 seconds")
    void iso8601Combined() {
      assertThat(PolicyTranslator.parseDurationSeconds("PT1H30M")).isEqualTo(5400);
    }

    @Test
    @DisplayName("compound duration 1h30m → 5400 seconds")
    void compoundDuration() {
      assertThat(PolicyTranslator.parseDurationSeconds("1h30m")).isEqualTo(5400);
    }

    @Test
    @DisplayName("null throws HatchetArgumentException")
    void nullDuration() {
      assertThatThrownBy(() -> PolicyTranslator.parseDurationSeconds(null))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("duration must not be null or blank");
    }

    @Test
    @DisplayName("blank string throws HatchetArgumentException")
    void blankDuration() {
      assertThatThrownBy(() -> PolicyTranslator.parseDurationSeconds("   "))
          .isInstanceOf(HatchetArgumentException.class);
    }

    @Test
    @DisplayName("invalid format throws HatchetArgumentException")
    void invalidFormat() {
      assertThatThrownBy(() -> PolicyTranslator.parseDurationSeconds("abc"))
          .isInstanceOf(HatchetArgumentException.class);
    }

    @Test
    @DisplayName("missing unit throws HatchetArgumentException")
    void missingUnit() {
      assertThatThrownBy(() -> PolicyTranslator.parseDurationSeconds("30"))
          .isInstanceOf(HatchetArgumentException.class);
    }

    @Test
    @DisplayName("unsupported unit throws HatchetArgumentException")
    void unsupportedUnit() {
      assertThatThrownBy(() -> PolicyTranslator.parseDurationSeconds("30w"))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("unsupported unit");
    }

    @Test
    @DisplayName("invalid ISO 8601 (PTxyz) throws HatchetArgumentException")
    void invalidIso8601() {
      assertThatThrownBy(() -> PolicyTranslator.parseDurationSeconds("PTxyz"))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("invalid duration");
    }
  }

  @Nested
  @DisplayName("translateWorkflow: workflow-level policy translation")
  class TranslateWorkflowTest {

    @Test
    @DisplayName("null policy throws HatchetArgumentException")
    void nullPolicy() {
      assertThatThrownBy(() -> PolicyTranslator.translateWorkflow(null))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("policy must not be null");
    }

    @Test
    @DisplayName("translates priority and concurrency correctly")
    void translatesPriorityAndConcurrency() {
      WorkflowPolicy policy =
          new WorkflowPolicy(
              new RetryPolicy() {
                @Override
                public int maxAttempts() {
                  return 3;
                }

                @Override
                public Backoff backoff() {
                  return new Backoff() {
                    @Override
                    public int base() {
                      return 1;
                    }

                    @Override
                    public int factor() {
                      return 2;
                    }

                    @Override
                    public int max() {
                      return 30;
                    }

                    @Override
                    public boolean jitter() {
                      return true;
                    }

                    @Override
                    public Class<Backoff> annotationType() {
                      return Backoff.class;
                    }
                  };
                }

                @Override
                public Class<RetryPolicy> annotationType() {
                  return RetryPolicy.class;
                }
              },
              new Timeout() {
                @Override
                public String duration() {
                  return "30s";
                }

                @Override
                public Class<Timeout> annotationType() {
                  return Timeout.class;
                }
              },
              new Priority() {
                @Override
                public int value() {
                  return 5;
                }

                @Override
                public Class<Priority> annotationType() {
                  return Priority.class;
                }
              },
              new Concurrency() {
                @Override
                public int maxRuns() {
                  return 10;
                }

                @Override
                public String key() {
                  return "${input.priority}";
                }

                @Override
                public ConcurrencyStrategy strategy() {
                  return ConcurrencyStrategy.CANCEL_IN_PROGRESS;
                }

                @Override
                public Class<Concurrency> annotationType() {
                  return Concurrency.class;
                }
              });

      var builder = PolicyTranslator.translateWorkflow(policy);

      assertThat(builder.getDefaultPriority()).isEqualTo(5);

      assertThat(builder.getConcurrency().getMaxRuns()).isEqualTo(10);
      assertThat(builder.getConcurrency().getExpression()).isEqualTo("input.priority");
    }

    @Test
    @DisplayName("concurrency with empty key does not set expression")
    void concurrencyWithEmptyKey() {
      WorkflowPolicy policy =
          new WorkflowPolicy(
              new RetryPolicy() {
                @Override
                public int maxAttempts() {
                  return 3;
                }

                @Override
                public Backoff backoff() {
                  return new Backoff() {
                    @Override
                    public int base() {
                      return 1;
                    }

                    @Override
                    public int factor() {
                      return 2;
                    }

                    @Override
                    public int max() {
                      return 30;
                    }

                    @Override
                    public boolean jitter() {
                      return true;
                    }

                    @Override
                    public Class<Backoff> annotationType() {
                      return Backoff.class;
                    }
                  };
                }

                @Override
                public Class<RetryPolicy> annotationType() {
                  return RetryPolicy.class;
                }
              },
              new Timeout() {
                @Override
                public String duration() {
                  return "30s";
                }

                @Override
                public Class<Timeout> annotationType() {
                  return Timeout.class;
                }
              },
              new Priority() {
                @Override
                public int value() {
                  return 0;
                }

                @Override
                public Class<Priority> annotationType() {
                  return Priority.class;
                }
              },
              new Concurrency() {
                @Override
                public int maxRuns() {
                  return 1;
                }

                @Override
                public String key() {
                  return "";
                }

                @Override
                public ConcurrencyStrategy strategy() {
                  return ConcurrencyStrategy.CANCEL_IN_PROGRESS;
                }

                @Override
                public Class<Concurrency> annotationType() {
                  return Concurrency.class;
                }
              });

      var builder = PolicyTranslator.translateWorkflow(policy);

      assertThat(builder.getConcurrency().getMaxRuns()).isEqualTo(1);
      assertThat(builder.getConcurrency().getExpression()).isEmpty();
    }
  }

  @Nested
  @DisplayName("translateStep: step-level policy translation (the overlay rules)")
  class TranslateStepTest {

    @Test
    @DisplayName("null workflow policy throws HatchetArgumentException")
    void nullWorkflowPolicy() {
      assertThatThrownBy(() -> PolicyTranslator.translateStep(null, null))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("workflow policy must not be null");
    }

    @Test
    @DisplayName("step null fields fallback to workflow defaults")
    void stepNullFieldsFallback() {
      WorkflowPolicy workflowPolicy =
          new WorkflowPolicy(
              new RetryPolicy() {
                @Override
                public int maxAttempts() {
                  return 5;
                }

                @Override
                public Backoff backoff() {
                  return new Backoff() {
                    @Override
                    public int base() {
                      return 1;
                    }

                    @Override
                    public int factor() {
                      return 2;
                    }

                    @Override
                    public int max() {
                      return 60;
                    }

                    @Override
                    public boolean jitter() {
                      return false;
                    }

                    @Override
                    public Class<Backoff> annotationType() {
                      return Backoff.class;
                    }
                  };
                }

                @Override
                public Class<RetryPolicy> annotationType() {
                  return RetryPolicy.class;
                }
              },
              new Timeout() {
                @Override
                public String duration() {
                  return "60s";
                }

                @Override
                public Class<Timeout> annotationType() {
                  return Timeout.class;
                }
              },
              new Priority() {
                @Override
                public int value() {
                  return 0;
                }

                @Override
                public Class<Priority> annotationType() {
                  return Priority.class;
                }
              },
              null);

      StepPolicy stepPolicy = new StepPolicy(null, null, null, null);

      var builder = PolicyTranslator.translateStep(stepPolicy, workflowPolicy);

      assertThat(builder.getTimeout()).isEqualTo("60s");
      assertThat(builder.getRetries()).isEqualTo(5);
      assertThat(builder.getBackoffFactor()).isEqualTo(2.0f);
      assertThat(builder.getBackoffMaxSeconds()).isEqualTo(60);
    }

    @Test
    @DisplayName("step non-null fields override workflow defaults")
    void stepNonNullOverrides() {
      WorkflowPolicy workflowPolicy =
          new WorkflowPolicy(
              new RetryPolicy() {
                @Override
                public int maxAttempts() {
                  return 5;
                }

                @Override
                public Backoff backoff() {
                  return new Backoff() {
                    @Override
                    public int base() {
                      return 1;
                    }

                    @Override
                    public int factor() {
                      return 2;
                    }

                    @Override
                    public int max() {
                      return 60;
                    }

                    @Override
                    public boolean jitter() {
                      return false;
                    }

                    @Override
                    public Class<Backoff> annotationType() {
                      return Backoff.class;
                    }
                  };
                }

                @Override
                public Class<RetryPolicy> annotationType() {
                  return RetryPolicy.class;
                }
              },
              new Timeout() {
                @Override
                public String duration() {
                  return "60s";
                }

                @Override
                public Class<Timeout> annotationType() {
                  return Timeout.class;
                }
              },
              new Priority() {
                @Override
                public int value() {
                  return 0;
                }

                @Override
                public Class<Priority> annotationType() {
                  return Priority.class;
                }
              },
              null);

      StepPolicy stepPolicy =
          new StepPolicy(
              new RetryPolicy() {
                @Override
                public int maxAttempts() {
                  return 2;
                }

                @Override
                public Backoff backoff() {
                  return new Backoff() {
                    @Override
                    public int base() {
                      return 5;
                    }

                    @Override
                    public int factor() {
                      return 10;
                    }

                    @Override
                    public int max() {
                      return 120;
                    }

                    @Override
                    public boolean jitter() {
                      return true;
                    }

                    @Override
                    public Class<Backoff> annotationType() {
                      return Backoff.class;
                    }
                  };
                }

                @Override
                public Class<RetryPolicy> annotationType() {
                  return RetryPolicy.class;
                }
              },
              new Timeout() {
                @Override
                public String duration() {
                  return "30s";
                }

                @Override
                public Class<Timeout> annotationType() {
                  return Timeout.class;
                }
              },
              null,
              null);

      var builder = PolicyTranslator.translateStep(stepPolicy, workflowPolicy);

      assertThat(builder.getTimeout()).isEqualTo("30s");
      assertThat(builder.getRetries()).isEqualTo(2);
      assertThat(builder.getBackoffFactor()).isEqualTo(10.0f);
      assertThat(builder.getBackoffMaxSeconds()).isEqualTo(120);
    }
  }

  @Nested
  @DisplayName("translateTask: v1 CreateTaskOpts policy translation (DAG Task 11 registrar)")
  class TranslateTaskTest {

    @Test
    @DisplayName("null workflow policy throws HatchetArgumentException")
    void nullWorkflowPolicy() {
      assertThatThrownBy(() -> PolicyTranslator.translateTask(null, null))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("workflow policy must not be null");
    }

    @Test
    @DisplayName("step null fields fallback to workflow defaults")
    void stepNullFieldsFallback() {
      WorkflowPolicy workflowPolicy =
          new WorkflowPolicy(retryPolicy(5, 2, 60), timeout("60s"), priority(0), null);

      var builder = PolicyTranslator.translateTask(null, workflowPolicy);

      assertThat(builder.getTimeout()).isEqualTo("60s");
      assertThat(builder.getRetries()).isEqualTo(5);
      assertThat(builder.getBackoffFactor()).isEqualTo(2.0f);
      assertThat(builder.getBackoffMaxSeconds()).isEqualTo(60);
      assertThat(builder.getRateLimitsCount()).isZero();
    }

    @Test
    @DisplayName("step rateLimit translates to v1 CreateTaskRateLimit (units=1 + CEL key + bucket)")
    void stepRateLimitTranslates() {
      WorkflowPolicy workflowPolicy =
          new WorkflowPolicy(retryPolicy(5, 2, 60), timeout("60s"), priority(0), null);
      StepPolicy stepPolicy =
          new StepPolicy(null, null, rateLimit(10, "5m", "${input.plan}"), null);

      var builder = PolicyTranslator.translateTask(stepPolicy, workflowPolicy);

      assertThat(builder.getRateLimitsCount()).isEqualTo(1);
      var rl = builder.getRateLimits(0);

      assertThat(rl.getUnits()).isEqualTo(1);
      assertThat(rl.getLimitValuesExpr()).isEqualTo("10");

      assertThat(rl.getKey()).isEqualTo("input.plan");
      assertThat(rl.getKeyExpr()).isEqualTo("input.plan");
      assertThat(rl.getDuration().name()).isEqualTo("MINUTE");
    }
  }

  @Nested
  @DisplayName("Rate-limit window→bucket mapping")
  class RateLimitBucketTest {

    @Test
    @DisplayName("window < 60s → SECOND bucket")
    void secondBucket() {
      assertThat(translateStepWindow("30s")).isEqualTo("SECOND");
    }

    @Test
    @DisplayName("window 60s..<3600s → MINUTE bucket")
    void minuteBucket() {
      assertThat(translateStepWindow("5m")).isEqualTo("MINUTE");
    }

    @Test
    @DisplayName("window 3600s..<86400s → HOUR bucket")
    void hourBucket() {
      assertThat(translateStepWindow("2h")).isEqualTo("HOUR");
    }

    @Test
    @DisplayName("window 86400s..<604800s → DAY bucket")
    void dayBucket() {
      assertThat(translateStepWindow("2d")).isEqualTo("DAY");
    }

    @Test
    @DisplayName("window 604800s..<2592000s → WEEK bucket")
    void weekBucket() {
      assertThat(translateStepWindow("7d")).isEqualTo("WEEK");
    }

    @Test
    @DisplayName("window >= 2592000s → MONTH bucket")
    void monthBucket() {
      assertThat(translateStepWindow("30d")).isEqualTo("MONTH");
    }

    private String translateStepWindow(String window) {
      WorkflowPolicy workflowPolicy =
          new WorkflowPolicy(retryPolicy(5, 2, 60), timeout("60s"), priority(0), null);
      StepPolicy stepPolicy = new StepPolicy(null, null, rateLimit(10, window, ""), null);
      var builder = PolicyTranslator.translateStep(stepPolicy, workflowPolicy);
      return builder.getRateLimits(0).getDuration().name();
    }
  }

  private static RetryPolicy retryPolicy(int maxAttempts, int factor, int max) {
    return new RetryPolicy() {
      @Override
      public int maxAttempts() {
        return maxAttempts;
      }

      @Override
      public Backoff backoff() {
        return new Backoff() {
          @Override
          public int base() {
            return 1;
          }

          @Override
          public int factor() {
            return factor;
          }

          @Override
          public int max() {
            return max;
          }

          @Override
          public boolean jitter() {
            return false;
          }

          @Override
          public Class<Backoff> annotationType() {
            return Backoff.class;
          }
        };
      }

      @Override
      public Class<RetryPolicy> annotationType() {
        return RetryPolicy.class;
      }
    };
  }

  private static Timeout timeout(String duration) {
    return new Timeout() {
      @Override
      public String duration() {
        return duration;
      }

      @Override
      public Class<Timeout> annotationType() {
        return Timeout.class;
      }
    };
  }

  private static Priority priority(int value) {
    return new Priority() {
      @Override
      public int value() {
        return value;
      }

      @Override
      public Class<Priority> annotationType() {
        return Priority.class;
      }
    };
  }

  private static RateLimit rateLimit(int value, String window, String key) {
    return new RateLimit() {
      @Override
      public int value() {
        return value;
      }

      @Override
      public String window() {
        return window;
      }

      @Override
      public String key() {
        return key;
      }

      @Override
      public Class<RateLimit> annotationType() {
        return RateLimit.class;
      }
    };
  }
}
