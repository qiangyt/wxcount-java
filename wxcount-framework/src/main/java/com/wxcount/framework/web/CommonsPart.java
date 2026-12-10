/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BusinessException;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import org.apache.commons.fileupload2.core.DiskFileItem;

final class CommonsPart implements Part {

  private static final Set<String> SINGLE_VALUE_SENSITIVE_HEADERS =
      Set.of("content-disposition", "content-type", "content-length", "content-transfer-encoding");

  private final DiskFileItem delegate;
  private final Supplier<Path> uploadLocation;

  CommonsPart(DiskFileItem delegate, Supplier<Path> uploadLocation) {
    this.delegate = delegate;
    this.uploadLocation = uploadLocation;
    for (String header : SINGLE_VALUE_SENSITIVE_HEADERS) {
      if (headerValues(header).size() > 1) {
        throw new BusinessException(
            SystemErrorCode.INVALID_ARGUMENT, "Duplicate single-value multipart header: " + header);
      }
    }
  }

  @Override
  public InputStream getInputStream() throws IOException {
    return delegate.getInputStream();
  }

  @Override
  public String getContentType() {
    return delegate.getContentType();
  }

  @Override
  public String getName() {
    return delegate.getFieldName();
  }

  @Override
  public String getSubmittedFileName() {
    return delegate.getName();
  }

  @Override
  public long getSize() {
    return delegate.getSize();
  }

  @Override
  public void write(String fileName) throws IOException {
    Path target = Path.of(fileName);
    Path location = uploadLocation.get();
    if (!target.isAbsolute()) {
      if (location == null) {
        throw new RequestParameterException(
            "Relative multipart destination requires MultipartConfig.location");
      }
      target = location.resolve(target);
    }
    try (InputStream source = getInputStream()) {
      Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
    }
  }

  @Override
  public void delete() throws IOException {
    delegate.delete();
  }

  @Override
  public String getHeader(String name) {
    Iterator<String> values = delegate.getHeaders().getHeaders(name);
    return values.hasNext() ? values.next() : null;
  }

  @Override
  public Collection<String> getHeaders(String name) {
    return headerValues(name);
  }

  private List<String> headerValues(String name) {
    List<String> values = new ArrayList<>();
    Iterator<String> iterator = delegate.getHeaders().getHeaders(name);
    iterator.forEachRemaining(values::add);
    return values;
  }

  @Override
  public Collection<String> getHeaderNames() {
    List<String> names = new ArrayList<>();
    delegate.getHeaders().getHeaderNames().forEachRemaining(names::add);
    return names;
  }

  boolean isFormField() {
    return delegate.isFormField();
  }

  String getString(Charset charset, long maxFieldBytes) throws IOException {
    if (getSize() > maxFieldBytes) {
      throw new RequestParameterException(
          "Multipart field exceeds the " + maxFieldBytes + "-byte limit");
    }
    try (Reader reader = StrictCharsets.reader(getInputStream(), charset)) {
      StringBuilder value = new StringBuilder();
      char[] buffer = new char[8192];
      int count = reader.read(buffer);
      while (count != -1) {
        value.append(buffer, 0, count);
        count = reader.read(buffer);
      }
      return value.toString();
    } catch (java.nio.charset.CharacterCodingException ex) {
      throw new RequestParameterException("Invalid multipart field encoding", ex);
    }
  }

  Path storagePath() {
    return delegate.getPath();
  }
}
