/*
 * Copyright (c) 2026 Yiting Qiang Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.common.document.parse;

import com.wxcount.common.document.parse.ir.ParseIR;
import java.io.IOException;
import java.io.InputStream;

@FunctionalInterface
public interface Parser {

  ParseIR parse(InputStream in, String format) throws IOException;
}
