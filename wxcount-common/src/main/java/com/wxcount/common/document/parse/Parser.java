package com.wxcount.common.document.parse;

import java.io.IOException;
import java.io.InputStream;

@FunctionalInterface
public interface Parser {

  ParseIR parse(InputStream in, String format) throws IOException;
}
