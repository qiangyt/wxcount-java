/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;

final class RequestParameters {

  private RequestParameters() {}

  @SuppressWarnings("PMD.UseConcurrentHashMap")
  static Map<String, String[]> resolve(
      BoundedRequestWrapper request,
      Path bodyFile,
      Charset encoding,
      int maxParameterCount,
      long maxFieldBytes) {
    Map<String, List<String>> values = new LinkedHashMap<>();
    ParameterBudget parameterBudget = new ParameterBudget(maxParameterCount);
    try {
      String query = request.getQueryString();
      if (query != null && !query.isEmpty()) {
        FormUrlEncodedParser.parse(
            new StringReader(query),
            StandardCharsets.UTF_8,
            values,
            parameterBudget,
            maxFieldBytes);
      }
      if (isContentType(request, MediaType.APPLICATION_FORM_URLENCODED)) {
        try (Reader reader = strictReader(bodyFile, encoding)) {
          FormUrlEncodedParser.parse(reader, encoding, values, parameterBudget, maxFieldBytes);
        }
      } else if (isMultipart(request)) {
        addMultipartFields(request.getParts(), encoding, values, parameterBudget, maxFieldBytes);
      }
    } catch (CharacterCodingException ex) {
      throw new RequestParameterException("Invalid request character encoding", ex);
    } catch (IOException ex) {
      throw new SystemException(SystemErrorCode.IO_ERROR, "Cannot resolve request parameters", ex);
    }
    Map<String, String[]> result = new LinkedHashMap<>();
    values.forEach((name, entries) -> result.put(name, entries.toArray(String[]::new)));
    return Collections.unmodifiableMap(result);
  }

  private static void addMultipartFields(
      Collection<Part> parts,
      Charset encoding,
      Map<String, List<String>> values,
      ParameterBudget parameterBudget,
      long maxFieldBytes)
      throws IOException {
    for (Part part : parts) {
      CommonsPart commonsPart = (CommonsPart) part;
      if (commonsPart.isFormField()) {
        if (part.getName() == null || part.getName().isEmpty()) {
          throw new RequestParameterException("Multipart field name must not be empty");
        }
        parameterBudget.consume();
        values
            .computeIfAbsent(part.getName(), ignored -> new ArrayList<>())
            .add(commonsPart.getString(encoding, maxFieldBytes));
      }
    }
  }

  private static Reader strictReader(Path bodyFile, Charset encoding) throws IOException {
    return StrictCharsets.reader(Files.newInputStream(bodyFile), encoding);
  }

  static boolean isMultipart(HttpServletRequest request) {
    return isContentType(request, MediaType.MULTIPART_FORM_DATA);
  }

  private static boolean isContentType(HttpServletRequest request, MediaType expected) {
    String contentType = request.getContentType();
    if (contentType == null) {
      return false;
    }
    try {
      return expected.isCompatibleWith(MediaType.parseMediaType(contentType));
    } catch (IllegalArgumentException ex) {
      throw new RequestParameterException("Invalid Content-Type", ex);
    }
  }
}
