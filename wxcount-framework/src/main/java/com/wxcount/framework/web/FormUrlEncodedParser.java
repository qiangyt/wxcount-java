/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import java.io.IOException;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class FormUrlEncodedParser {

  private FormUrlEncodedParser() {}

  static void parse(
      Reader reader,
      Charset charset,
      Map<String, List<String>> parameters,
      ParameterBudget budget,
      long maxFieldBytes)
      throws IOException {
    if (reader == null) {
      return;
    }
    BoundedBytes name = new BoundedBytes(maxFieldBytes);
    BoundedBytes value = new BoundedBytes(maxFieldBytes);
    boolean readingValue = false;
    boolean segmentHasData = false;
    int character = reader.read();
    while (character != -1) {
      if (character == '&') {
        if (segmentHasData) {
          add(name, value, charset, parameters, budget);
        }
        name.reset();
        value.reset();
        readingValue = false;
        segmentHasData = false;
      } else if (character == '=' && !readingValue) {
        readingValue = true;
        segmentHasData = true;
      } else {
        segmentHasData = true;
        if (character == '%') {
          int high = readHexDigit(reader);
          int low = readHexDigit(reader);
          (readingValue ? value : name).write((high << 4) | low);
        } else if (character == '+') {
          (readingValue ? value : name).write(' ');
        } else if (character < 128) {
          (readingValue ? value : name).write(character);
        } else {
          byte[] encoded = String.valueOf((char) character).getBytes(charset);
          (readingValue ? value : name).write(encoded);
        }
      }
      character = reader.read();
    }
    if (segmentHasData) {
      add(name, value, charset, parameters, budget);
    }
  }

  private static int readHexDigit(Reader reader) throws IOException {
    int character = reader.read();
    int digit = character == -1 ? -1 : Character.digit((char) character, 16);
    if (digit < 0) {
      throw new RequestParameterException("Invalid percent escape");
    }
    return digit;
  }

  private static void add(
      BoundedBytes name,
      BoundedBytes value,
      Charset charset,
      Map<String, List<String>> parameters,
      ParameterBudget budget) {
    budget.consume();
    String decodedName = decode(name, charset);
    if (decodedName.isEmpty()) {
      throw new RequestParameterException("Request parameter name must not be empty");
    }
    String decodedValue = decode(value, charset);
    parameters.computeIfAbsent(decodedName, ignored -> new ArrayList<>()).add(decodedValue);
  }

  private static String decode(BoundedBytes bytes, Charset charset) {
    CharsetDecoder decoder =
        charset
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT);
    try {
      return decoder.decode(ByteBuffer.wrap(bytes.buffer, 0, bytes.size)).toString();
    } catch (CharacterCodingException ex) {
      throw new RequestParameterException("Invalid URL-encoded parameter", ex);
    }
  }

  private static final class BoundedBytes {

    private final long maximum;
    private byte[] buffer = new byte[32];
    private int size;

    private BoundedBytes(long maximum) {
      this.maximum = maximum;
    }

    private void write(int value) {
      ensureCapacity(1);
      buffer[size] = (byte) value;
      size++;
    }

    private void write(byte[] bytes) {
      ensureCapacity(bytes.length);
      System.arraycopy(bytes, 0, buffer, size, bytes.length);
      size += bytes.length;
    }

    private void ensureCapacity(int additional) {
      if (size + additional > maximum) {
        throw new RequestParameterException(
            "Request parameter field exceeds the " + maximum + "-byte limit");
      }
      if (size + additional <= buffer.length) {
        return;
      }
      int capacity = buffer.length;
      while (capacity < size + additional) {
        capacity = (int) Math.min(maximum, capacity * 2L);
      }
      buffer = java.util.Arrays.copyOf(buffer, capacity);
    }

    private void reset() {
      size = 0;
    }
  }
}
