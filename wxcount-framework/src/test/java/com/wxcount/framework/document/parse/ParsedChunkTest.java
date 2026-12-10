/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.document.parse;

import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.LayoutBlock;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ParsedChunk")
class ParsedChunkTest {

  @Test
  @DisplayName("accessor 透传全部分量（含 layoutBlocks 列表）")
  void accessors_passThrough() {
    LayoutBlock block = new LayoutBlock(1, new double[] {0.1, 0.2, 0.3, 0.4}, "xy", 100, 200);
    ParsedChunk chunk = new ParsedChunk(0, "正文内容", 42, 1, "章/节", BlockType.TITLE, List.of(block));

    assertThat(chunk.chunkIndex()).isEqualTo(0);
    assertThat(chunk.content()).isEqualTo("正文内容");
    assertThat(chunk.tokenCount()).isEqualTo(42);
    assertThat(chunk.pageNo()).isEqualTo(1);
    assertThat(chunk.pathContext()).isEqualTo("章/节");
    assertThat(chunk.blockType()).isEqualTo(BlockType.TITLE);
    assertThat(chunk.layoutBlocks()).containsExactly(block);
  }

  @Test
  @DisplayName("FLAT 模式：pathContext 与 layoutBlocks 为 null（无层级上下文 / 无版面信息）")
  void flatMode_nullablesAreNull() {
    ParsedChunk chunk = new ParsedChunk(2, "flat", 10, 1, null, BlockType.TEXT, null);

    assertThat(chunk.pathContext()).isNull();
    assertThat(chunk.layoutBlocks()).isNull();
    assertThat(chunk.blockType()).isEqualTo(BlockType.TEXT);
  }

  @Test
  @DisplayName("equals/hashCode：同分量相等，异分量不等")
  void equalsAndHashCode() {
    LayoutBlock block = new LayoutBlock(1, new double[] {0.1}, "xy", 100, 200);
    ParsedChunk a = new ParsedChunk(0, "c", 1, 1, "p", BlockType.TEXT, List.of(block));
    ParsedChunk b = new ParsedChunk(0, "c", 1, 1, "p", BlockType.TEXT, List.of(block));
    ParsedChunk c = new ParsedChunk(1, "c", 1, 1, "p", BlockType.TEXT, List.of(block));

    assertThat(a).isEqualTo(b).hasSameHashCodeAs(b);
    assertThat(a).isNotEqualTo(c);
    assertThat(a.toString()).contains("ParsedChunk");
  }
}
