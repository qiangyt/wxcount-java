/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

final class CachedServletInputStream extends ServletInputStream {

  private final InputStream delegate;
  private long remaining;

  CachedServletInputStream(InputStream delegate, long size) {
    this.delegate = delegate;
    this.remaining = size;
  }

  @Override
  public int read() throws IOException {
    int value = delegate.read();
    if (value == -1) {
      remaining = 0;
    } else {
      remaining--;
    }
    return value;
  }

  @Override
  public int read(byte[] bytes, int offset, int length) throws IOException {
    Objects.checkFromIndexSize(offset, length, bytes.length);
    int count = delegate.read(bytes, offset, length);
    if (count == -1) {
      remaining = 0;
    } else {
      remaining -= count;
    }
    return count;
  }

  @Override
  public void close() throws IOException {
    delegate.close();
  }

  @Override
  public boolean isFinished() {
    return remaining == 0;
  }

  @Override
  public boolean isReady() {
    return true;
  }

  @Override
  public void setReadListener(ReadListener readListener) {
    throw new SystemException(
        SystemErrorCode.ILLEGAL_STATE, "Bounded request bodies support synchronous reads only");
  }
}
