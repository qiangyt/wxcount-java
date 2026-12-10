/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse.ir;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record Node(
    @JsonProperty("type") BlockType blockType,
    @JsonProperty("text") String text,
    @JsonProperty("composing_blocks") List<LayoutBlock> layoutBlocks,
    @JsonProperty("id") int id,
    @JsonProperty("parent_id") int parentId,
    @JsonProperty("path_info") PathInfo pathInfo,
    @JsonProperty("image") List<ImageRef> image,
    @JsonProperty("vlm_understanding") String vlmUnderstanding,
    @JsonProperty("formula") String formula) {}
