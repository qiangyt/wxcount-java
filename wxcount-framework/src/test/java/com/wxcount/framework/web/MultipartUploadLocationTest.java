/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.ServletContext;
import jakarta.servlet.annotation.MultipartConfig;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;

class MultipartUploadLocationTest {

  @TempDir Path temporaryDirectory;

  @Test
  void resolvesTypeMultipartConfigLocation() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setAttribute(
        HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE,
        new HandlerMethod(new Controller(), Controller.class.getMethod("upload")));

    assertThat(MultipartUploadLocation.resolve(request, null)).isEqualTo(Path.of("/tmp/uploads"));
  }

  @Test
  void resolvesProgrammingConfigRelativeToServletContextTempdir() {
    MockServletContext context = new MockServletContext();
    context.setAttribute(ServletContext.TEMPDIR, temporaryDirectory.toFile());
    MockHttpServletRequest request = new MockHttpServletRequest(context);
    request.setAttribute("multipartConfig", new MultipartConfigElement("uploads"));

    assertThat(MultipartUploadLocation.resolve(request, null))
        .isEqualTo(temporaryDirectory.resolve("uploads"));
  }

  @Test
  void explicitConfigurationHasPriorityOverRequestAttribute() {
    MockServletContext context = new MockServletContext();
    context.setAttribute(ServletContext.TEMPDIR, temporaryDirectory.toFile());
    MockHttpServletRequest request = new MockHttpServletRequest(context);
    request.setAttribute("multipartConfig", new MultipartConfigElement("attribute-uploads"));

    assertThat(
            MultipartUploadLocation.resolve(
                request, new MultipartConfigElement("explicit-uploads").getLocation()))
        .isEqualTo(temporaryDirectory.resolve("explicit-uploads"));
  }

  @Test
  void returnsNullWhenNoReliableLocationExists() {
    assertThat(MultipartUploadLocation.resolve(new MockHttpServletRequest(), null)).isNull();
  }

  @MultipartConfig(location = "/tmp/uploads")
  static class Controller {

    public void upload() {}
  }
}
