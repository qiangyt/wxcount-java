/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.ServletContext;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.http.HttpServletRequest;
import java.io.File;
import java.nio.file.Path;
import java.util.Enumeration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

final class MultipartUploadLocation {

  private MultipartUploadLocation() {}

  static Path resolve(HttpServletRequest request, String configuredLocation) {
    Path explicitLocation = resolveLocation(request, configuredLocation);
    if (explicitLocation != null) {
      return explicitLocation;
    }
    Enumeration<String> names = request.getAttributeNames();
    while (names.hasMoreElements()) {
      Object value = request.getAttribute(names.nextElement());
      if (value instanceof MultipartConfigElement config) {
        Path location = resolveLocation(request, config.getLocation());
        if (location != null) {
          return location;
        }
      }
    }
    Path handlerLocation = handlerLocation(request);
    return handlerLocation != null ? handlerLocation : null;
  }

  private static Path handlerLocation(HttpServletRequest request) {
    Object handler = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
    if (!(handler instanceof HandlerMethod handlerMethod)) {
      return null;
    }
    MultipartConfig typeConfig = handlerMethod.getBeanType().getAnnotation(MultipartConfig.class);
    return typeConfig == null ? null : resolveLocation(request, typeConfig.location());
  }

  private static Path resolveLocation(HttpServletRequest request, String location) {
    if (location == null || location.isBlank()) {
      return null;
    }
    Path path = Path.of(location);
    if (path.isAbsolute()) {
      return path.normalize();
    }
    ServletContext context = request.getServletContext();
    Object tempdir = context == null ? null : context.getAttribute(ServletContext.TEMPDIR);
    if (!(tempdir instanceof File directory)) {
      return null;
    }
    return directory.toPath().resolve(path).normalize();
  }
}
