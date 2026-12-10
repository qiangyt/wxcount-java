/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import jakarta.servlet.http.HttpServletRequest;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

final class StrictCharsets {

  static final Charset UTF_8 = StandardCharsets.UTF_8;

  private StrictCharsets() {}

  static Charset resolveEncoding(HttpServletRequest request) {
    String declared = request.getCharacterEncoding();
    return declared == null ? StandardCharsets.UTF_8 : Charset.forName(declared);
  }

  static Reader reader(InputStream input, Charset charset) {
    CharsetDecoder decoder =
        charset
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT);
    return new InputStreamReader(input, decoder);
  }
}
