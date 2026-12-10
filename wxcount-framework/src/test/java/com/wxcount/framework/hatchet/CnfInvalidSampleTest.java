package com.wxcount.framework.hatchet;

import com.wxcount.framework.hatchet.sdk.HatchetErrorCode;
import com.wxcount.framework.hatchet.sdk.HatchetStateException;
import com.wxcount.framework.hatchet.sdk.WorkflowBuilder;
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
              "CnfInvalidSample 严禁出现 Spring stereotype（@Component/@Service 等）——"
                  + "否则启动期被 HatchetWorkflowAutoRegistrar 扫描注册 → 校验失败 → app 起不来。"
                  + "实际发现注解: %s",
              type.getName())
          .isNotEqualTo(Component.class)
          .isNotEqualTo(Service.class);
      assertThat(type.getPackageName())
          .as(
              "CnfInvalidSample 不应标注 org.springframework.stereotype 包下的 stereotype: %s",
              type.getName())
          .doesNotStartWith("org.springframework.stereotype");
    }
  }
}
