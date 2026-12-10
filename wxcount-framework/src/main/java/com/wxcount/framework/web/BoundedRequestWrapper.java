/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BusinessException;
import jakarta.servlet.AsyncContext;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class BoundedRequestWrapper extends HttpServletRequestWrapper {

  public static final int DEFAULT_MAX_PARAMETERS = 1000;

  public static final int DEFAULT_MAX_PARTS = 50;

  public static final long DEFAULT_MAX_FIELD_BYTES = 1024L * 1024;

  private final long maxBytes;
  private final int maxParameterCount;
  private final int maxPartCount;
  private final long maxFieldBytes;
  private final TemporaryRequestCache cache;
  private final HttpServletResponse response;
  private final String configuredUploadLocation;
  private final ReentrantLock accessLock = new ReentrantLock();
  private Charset encoding;
  private ServletInputStream inputStream;
  private BufferedReader reader;
  private boolean inputStreamOpened;
  private boolean inputStreamClosed;
  private boolean readerOpened;
  private boolean parametersResolved;
  private Map<String, String[]> parameters;
  private List<Part> parts;
  private boolean cleaned;

  public BoundedRequestWrapper(HttpServletRequest request, long maxBytes) throws IOException {
    this(
        request,
        maxBytes,
        DEFAULT_MAX_PARAMETERS,
        DEFAULT_MAX_PARTS,
        TemporaryRequestCache.globalBudget());
  }

  BoundedRequestWrapper(
      HttpServletRequest request,
      long maxBytes,
      int maxParameterCount,
      int maxPartCount,
      RequestCacheBudget budget)
      throws IOException {
    this(request, null, maxBytes, maxParameterCount, maxPartCount, budget);
  }

  BoundedRequestWrapper(
      HttpServletRequest request,
      HttpServletResponse response,
      long maxBytes,
      int maxParameterCount,
      int maxPartCount,
      RequestCacheBudget budget)
      throws IOException {
    this(request, response, maxBytes, maxParameterCount, maxPartCount, budget, null);
  }

  BoundedRequestWrapper(
      HttpServletRequest request,
      HttpServletResponse response,
      long maxBytes,
      int maxParameterCount,
      int maxPartCount,
      RequestCacheBudget budget,
      String configuredUploadLocation)
      throws IOException {
    this(
        request,
        response,
        maxBytes,
        maxParameterCount,
        maxPartCount,
        budget,
        configuredUploadLocation,
        DEFAULT_MAX_FIELD_BYTES);
  }

  BoundedRequestWrapper(
      HttpServletRequest request,
      HttpServletResponse response,
      long maxBytes,
      int maxParameterCount,
      int maxPartCount,
      RequestCacheBudget budget,
      String configuredUploadLocation,
      long maxFieldBytes)
      throws IOException {
    super(Objects.requireNonNull(request, "request must not be null"));
    if (maxBytes < 0
        || maxBytes > Long.MAX_VALUE / 2L
        || maxParameterCount < 0
        || maxPartCount < 1
        || maxFieldBytes < 0
        || maxFieldBytes > Integer.MAX_VALUE) {
      throw new BusinessException(
          SystemErrorCode.INVALID_ARGUMENT, "Invalid request limit configuration");
    }
    this.maxBytes = maxBytes;
    this.maxParameterCount = maxParameterCount;
    this.maxPartCount = maxPartCount;
    this.maxFieldBytes = maxFieldBytes;
    this.response = response;
    this.configuredUploadLocation = configuredUploadLocation;
    this.encoding = StrictCharsets.resolveEncoding(request);
    this.cache = TemporaryRequestCache.create(request, maxBytes, budget);
  }

  @Override
  public AsyncContext startAsync() {
    if (response == null) {
      throw new BusinessException(
          SystemErrorCode.ILLEGAL_STATE, "Asynchronous dispatch requires a wrapped response");
    }
    return startAsync(this, response);
  }

  @Override
  public AsyncContext startAsync(ServletRequest request, ServletResponse response) {
    AsyncContext asyncContext = super.startAsync(request, response);
    asyncContext.addListener(new RequestCleanupListener(this::cleanup));
    return asyncContext;
  }

  @Override
  public void setCharacterEncoding(String charsetName) {
    if (charsetName == null) {
      return;
    }
    Charset selected = Charset.forName(charsetName);
    accessLock.lock();
    try {
      if (readerOpened || parametersResolved || parts != null) {
        return;
      }
      encoding = selected;
      try {
        super.setCharacterEncoding(charsetName);
      } catch (java.io.UnsupportedEncodingException ex) {
        throw new BusinessException(
            SystemErrorCode.INVALID_ARGUMENT, "Unsupported character encoding", ex);
      }
    } finally {
      accessLock.unlock();
    }
  }

  @Override
  public String getCharacterEncoding() {
    return encoding.name();
  }

  @Override
  public ServletInputStream getInputStream() throws IOException {
    accessLock.lock();
    try {
      if (readerOpened) {
        throw new BusinessException(
            SystemErrorCode.INVALID_ARGUMENT, "getReader() has already been called");
      }
      if (inputStream == null || inputStreamClosed) {
        inputStream =
            new CachedServletInputStream(Files.newInputStream(cache.bodyFile()), cache.bodySize());
        inputStreamClosed = false;
      }
      inputStreamOpened = true;
      return inputStream;
    } finally {
      accessLock.unlock();
    }
  }

  @Override
  @SuppressWarnings("PMD.CloseResource")
  public BufferedReader getReader() throws IOException {
    accessLock.lock();
    try {
      if (readerOpened) {
        return reader;
      }
      if (inputStreamOpened) {
        throw new BusinessException(
            SystemErrorCode.INVALID_ARGUMENT, "getInputStream() has already been called");
      }
      reader = new BufferedReader(StrictCharsets.reader(getInputStream(), encoding));
      readerOpened = true;
      return reader;
    } finally {
      accessLock.unlock();
    }
  }

  @Override
  public String getParameter(String name) {
    String[] values = getParameterMap().get(name);
    return values == null || values.length == 0 ? null : values[0];
  }

  @Override
  public String[] getParameterValues(String name) {
    return getParameterMap().get(name);
  }

  @Override
  public Enumeration<String> getParameterNames() {
    return Collections.enumeration(getParameterMap().keySet());
  }

  @Override
  public Map<String, String[]> getParameterMap() {
    accessLock.lock();
    try {
      if (parameters == null) {
        parameters =
            RequestParameters.resolve(
                this, cache.bodyFile(), encoding, maxParameterCount, maxFieldBytes);
        parametersResolved = true;
      }
      return parameters;
    } finally {
      accessLock.unlock();
    }
  }

  @Override
  public Collection<Part> getParts() throws IOException {
    accessLock.lock();
    try {
      if (parts == null) {
        parts = parseMultipart();
      }
      return parts;
    } finally {
      accessLock.unlock();
    }
  }

  private List<Part> parseMultipart() throws IOException {
    if (!RequestParameters.isMultipart(this)) {
      throw new BusinessException(
          SystemErrorCode.INVALID_ARGUMENT, "Request Content-Type is not multipart/form-data");
    }
    return MultipartRequestParser.parse(this, maxBytes, maxPartCount);
  }

  @Override
  public Part getPart(String name) throws IOException {
    return getParts().stream()
        .filter(part -> part.getName().equals(name))
        .findFirst()
        .orElseThrow(() -> new IOException("Part not found: " + name));
  }

  void resetBodyStream() throws IOException {
    accessLock.lock();
    try {
      if (readerOpened) {
        throw new BusinessException(
            SystemErrorCode.INVALID_ARGUMENT, "Cannot reset body after getReader()");
      }
      if (inputStream != null) {
        inputStream.close();
        inputStreamClosed = true;
      }
      inputStreamOpened = false;
    } finally {
      accessLock.unlock();
    }
  }

  Path resolveUploadLocation() {
    return MultipartUploadLocation.resolve(this, configuredUploadLocation);
  }

  Path cacheDirectory() {
    return cache.directory();
  }

  public void cleanup() {
    cleanup(null);
  }

  void cleanup(Throwable original) {
    accessLock.lock();
    try {
      if (cleaned) {
        return;
      }
      Throwable firstFailure = null;
      try {
        if (reader != null) {
          reader.close();
        } else if (inputStream != null) {
          inputStream.close();
        }
      } catch (IOException | RuntimeException ex) {
        firstFailure = ex;
        log.warn("Failed to close bounded request cache stream", ex);
      }
      if (parts != null) {
        for (Part part : parts) {
          try {
            part.delete();
          } catch (IOException | RuntimeException ex) {
            if (firstFailure == null) {
              firstFailure = ex;
            }
            log.warn("Failed to delete multipart temporary part", ex);
          }
        }
      }
      cleaned = cache.delete(original);
      if (firstFailure != null && original != null) {
        original.addSuppressed(firstFailure);
      }
    } finally {
      accessLock.unlock();
    }
  }
}
