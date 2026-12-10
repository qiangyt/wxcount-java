package com.wxcount.framework.document.parse;

import com.wxcount.common.document.parse.BlockType;
import com.wxcount.common.document.parse.LayoutBlock;
import java.util.List;

public record ParsedChunk(
    int chunkIndex,
    String content,
    int tokenCount,
    int pageNo,
    String pathContext,
    BlockType blockType,
    List<LayoutBlock> layoutBlocks) {}
