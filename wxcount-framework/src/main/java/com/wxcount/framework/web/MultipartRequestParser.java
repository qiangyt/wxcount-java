/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import jakarta.servlet.http.Part;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.apache.commons.fileupload2.core.DiskFileItem;
import org.apache.commons.fileupload2.core.DiskFileItemFactory;
import org.apache.commons.fileupload2.core.FileItemHeaders;
import org.apache.commons.fileupload2.core.FileItemInput;
import org.apache.commons.fileupload2.core.FileItemInputIterator;
import org.apache.commons.fileupload2.jakarta.JakartaServletFileUpload;

final class MultipartRequestParser {

  private MultipartRequestParser() {}

  static List<Part> parse(BoundedRequestWrapper request, long maxBytes, int maxPartCount)
      throws IOException {
    Path partDirectory = Files.createDirectories(request.cacheDirectory().resolve("parts"));
    DiskFileItemFactory factory =
        DiskFileItemFactory.builder().setPath(partDirectory).setBufferSize(64 * 1024).get();
    JakartaServletFileUpload<DiskFileItem, DiskFileItemFactory> upload =
        new JakartaServletFileUpload<>(factory) {
          @Override
          public String getFieldName(FileItemHeaders headers) {
            String fieldName = super.getFieldName(headers);
            if (fieldName == null || fieldName.isEmpty()) {
              throw new RequestParameterException("Multipart field name must not be empty");
            }
            return fieldName;
          }
        };
    upload.setHeaderCharset(StrictCharsets.UTF_8);
    upload.setSizeMax(maxBytes);
    upload.setFileCountMax(maxPartCount);
    upload.setFileSizeMax(maxBytes);
    try {
      validateHeaders(request, upload, maxPartCount);
      request.resetBodyStream();
      List<DiskFileItem> items = upload.parseRequest(request);
      List<Part> adapted = new ArrayList<>(items.size());
      for (DiskFileItem item : items) {
        adapted.add(new CommonsPart(item, request::resolveUploadLocation));
      }
      return Collections.unmodifiableList(adapted);
    } catch (IOException | RuntimeException ex) {
      try {
        TemporaryRequestCache.deleteTree(partDirectory);
      } catch (IOException | RuntimeException cleanupFailure) {
        ex.addSuppressed(cleanupFailure);
      }
      if (ex instanceof RequestParameterException parameterException) {
        throw parameterException;
      }
      throw new RequestParameterException("Cannot parse multipart body", ex);
    }
  }

  private static void validateHeaders(
      BoundedRequestWrapper request,
      JakartaServletFileUpload<DiskFileItem, DiskFileItemFactory> upload,
      int maxPartCount)
      throws IOException {
    FileItemInputIterator iterator = upload.getItemIterator(request);
    int count = 0;
    while (iterator.hasNext()) {
      FileItemInput input = iterator.next();
      if (input.getFieldName() == null || input.getFieldName().isEmpty()) {
        throw new RequestParameterException("Multipart field name must not be empty");
      }
      count++;
      if (count > maxPartCount) {
        throw new RequestParameterException(
            "Multipart part count exceeds the " + maxPartCount + " limit");
      }
    }
  }
}
