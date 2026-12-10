/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.HatchetErrorCode;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.WorkflowBuilder;
import java.lang.annotation.Annotation;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CnfInvalidSampleTest {

  @Test
  void from_cnfInvalidSample_shouldThrowConditionGroupInvalid() {
    assertThatThrownBy(() -> WorkflowBuilder.from(CnfInvalidSample.class))
        .isInstanceOf(HatchetStateException.class)
        .hasMessageContaining(CnfInvalidSample.OR_GROUP_ID)
        .hasMessageContaining("SKIP")
        .hasMessageContaining("CANCEL")
        .hasMessageContaining(CnfInvalidSample.WORKFLOW_NAME)
        .hasMessageContaining(CnfInvalidSample.GATED_READABLE_ID)
        .extracting(ex -> ((HatchetStateException) ex).getErrorCode())
        .isEqualTo(HatchetErrorCode.CONDITION_GROUP_INVALID);
  }

  @Test
  void cnfInvalidSample_shouldNotBeSpringBean() {
    Annotation[] annotations = CnfInvalidSample.class.getAnnotations();
    for (Annotation annotation : annotations) {
      Class<? extends Annotation> type = annotation.annotationType();
      assertThat(type)
          .as(
              "CnfInvalidSample must not carry any Spring stereotype (@Component/@Service etc.) - "
                  + "otherwise it would be scanned and registered by HatchetWorkflowAutoRegistrar at startup -> validation fails -> app cannot start. "
                  + "Actual annotation found: %s",
              type.getName())
          .isNotEqualTo(Component.class)
          .isNotEqualTo(Service.class);
      assertThat(type.getPackageName())
          .as(
              "CnfInvalidSample must not be annotated with a stereotype under org.springframework.stereotype: %s",
              type.getName())
          .doesNotStartWith("org.springframework.stereotype");
    }
  }
}
