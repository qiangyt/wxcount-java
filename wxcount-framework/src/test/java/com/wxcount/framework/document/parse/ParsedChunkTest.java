/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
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
  @DisplayName("accessors pass through all components (including the layoutBlocks list)")
  void accessors_passThrough() {
    LayoutBlock block = new LayoutBlock(1, new double[] {0.1, 0.2, 0.3, 0.4}, "xy", 100, 200);
    ParsedChunk chunk =
        new ParsedChunk(0, "body text", 42, 1, "chapter/section", BlockType.TITLE, List.of(block));

    assertThat(chunk.chunkIndex()).isEqualTo(0);
    assertThat(chunk.content()).isEqualTo("body text");
    assertThat(chunk.tokenCount()).isEqualTo(42);
    assertThat(chunk.pageNo()).isEqualTo(1);
    assertThat(chunk.pathContext()).isEqualTo("chapter/section");
    assertThat(chunk.blockType()).isEqualTo(BlockType.TITLE);
    assertThat(chunk.layoutBlocks()).containsExactly(block);
  }

  @Test
  @DisplayName(
      "FLAT mode: pathContext and layoutBlocks are null (no hierarchy context / no layout info)")
  void flatMode_nullablesAreNull() {
    ParsedChunk chunk = new ParsedChunk(2, "flat", 10, 1, null, BlockType.TEXT, null);

    assertThat(chunk.pathContext()).isNull();
    assertThat(chunk.layoutBlocks()).isNull();
    assertThat(chunk.blockType()).isEqualTo(BlockType.TEXT);
  }

  @Test
  @DisplayName("equals/hashCode: equal components match, differing components do not")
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
