/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("HatchetDurations")
class HatchetDurationsTest {

  @Nested
  @DisplayName("word form - engine admin upsert / DB default 写入形态")
  class WordFormTest {

    @Test
    @DisplayName("engine admin upsert 形态（N UNIT，大写枚举词）")
    void shouldParseEngineWordForm() {
      assertThat(HatchetDurations.parseSeconds("1 SECOND")).isEqualTo(1L);
      assertThat(HatchetDurations.parseSeconds("1 MINUTE")).isEqualTo(60L);
      assertThat(HatchetDurations.parseSeconds("1 HOUR")).isEqualTo(3600L);
      assertThat(HatchetDurations.parseSeconds("1 DAY")).isEqualTo(86400L);
      assertThat(HatchetDurations.parseSeconds("1 WEEK")).isEqualTo(604800L);
      assertThat(HatchetDurations.parseSeconds("1 MONTH")).isEqualTo(2592000L);
      assertThat(HatchetDurations.parseSeconds("1 YEAR")).isEqualTo(31557600L);
    }

    @Test
    @DisplayName("DB default 形态（小写带空格）与复数形态")
    void shouldParseDbDefaultAndPluralForms() {
      assertThat(HatchetDurations.parseSeconds("1 minute")).isEqualTo(60L);
      assertThat(HatchetDurations.parseSeconds("5 minutes")).isEqualTo(300L);
      assertThat(HatchetDurations.parseSeconds("2 hours")).isEqualTo(7200L);
    }

    @Test
    @DisplayName("带倍数的词形态按倍数换算")
    void shouldScaleWordForm() {
      assertThat(HatchetDurations.parseSeconds("30 seconds")).isEqualTo(30L);
      assertThat(HatchetDurations.parseSeconds("7 days")).isEqualTo(604800L);
    }
  }

  @Nested
  @DisplayName("go duration form - workflow 注册路径写入形态")
  class GoDurationFormTest {

    @Test
    @DisplayName("单/多单位组合")
    void shouldParseGoDurationStrings() {
      assertThat(HatchetDurations.parseSeconds("42s")).isEqualTo(42L);
      assertThat(HatchetDurations.parseSeconds("11m")).isEqualTo(660L);
      assertThat(HatchetDurations.parseSeconds("1h")).isEqualTo(3600L);
      assertThat(HatchetDurations.parseSeconds("42m30s")).isEqualTo(2550L);
      assertThat(HatchetDurations.parseSeconds("1h30m")).isEqualTo(5400L);
      assertThat(HatchetDurations.parseSeconds("1h30m5s")).isEqualTo(5405L);
      assertThat(HatchetDurations.parseSeconds("0s")).isEqualTo(0L);
    }

    @Test
    @DisplayName("小数与毫秒按秒四舍五入（对齐 PG ::bigint 语义）")
    void shouldRoundDecimalsAndMillis() {
      assertThat(HatchetDurations.parseSeconds("1.5h")).isEqualTo(5400L);
      assertThat(HatchetDurations.parseSeconds("1500ms")).isEqualTo(2L);
      assertThat(HatchetDurations.parseSeconds("500ms")).isEqualTo(1L);
    }
  }

  @Nested
  @DisplayName("legacy form - 存量行的日/周/年后缀")
  class LegacyFormTest {

    @Test
    @DisplayName("legacy 单后缀按 PG 语义换算")
    void shouldParseLegacySuffixes() {
      assertThat(HatchetDurations.parseSeconds("1d")).isEqualTo(86400L);
      assertThat(HatchetDurations.parseSeconds("10d")).isEqualTo(864000L);
      assertThat(HatchetDurations.parseSeconds("1w")).isEqualTo(604800L);
      assertThat(HatchetDurations.parseSeconds("1y")).isEqualTo(31557600L);
    }
  }

  @Nested
  @DisplayName("fail-fast - 非法窗口字符串")
  class FailFastTest {

    @Test
    @DisplayName("非法输入应抛 HatchetArgumentException（不静默回退默认值）")
    void shouldThrowOnInvalidInput() {

      assertThatThrownBy(() -> HatchetDurations.parseSeconds("bad"))
          .isInstanceOf(HatchetArgumentException.class)
          .hasMessageContaining("bad");
      assertThatThrownBy(() -> HatchetDurations.parseSeconds("42"))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> HatchetDurations.parseSeconds("-1.5h"))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> HatchetDurations.parseSeconds("100ns"))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> HatchetDurations.parseSeconds("100us"))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> HatchetDurations.parseSeconds("30s1d"))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> HatchetDurations.parseSeconds("1.5d"))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> HatchetDurations.parseSeconds(null))
          .isInstanceOf(HatchetArgumentException.class);
      assertThatThrownBy(() -> HatchetDurations.parseSeconds(" "))
          .isInstanceOf(HatchetArgumentException.class);

      assertThatThrownBy(() -> HatchetDurations.parseSeconds("MINUTE"))
          .isInstanceOf(HatchetArgumentException.class);
    }
  }
}
