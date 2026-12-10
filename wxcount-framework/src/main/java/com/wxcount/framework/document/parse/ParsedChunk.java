/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.parse;

import com.wxcount.common.document.parse.ir.BlockType;
import com.wxcount.common.document.parse.ir.LayoutBlock;
import java.util.List;

public record ParsedChunk(
    int chunkIndex,
    String content,
    int tokenCount,
    int pageNo,
    String pathContext,
    BlockType blockType,
    List<LayoutBlock> layoutBlocks) {}
