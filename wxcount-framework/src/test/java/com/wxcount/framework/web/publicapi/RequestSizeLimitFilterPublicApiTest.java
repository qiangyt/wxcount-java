/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web.publicapi;

import com.wxcount.common.json.JacksonHelper;
import com.wxcount.framework.web.RequestSizeLimitFilter;
import jakarta.servlet.MultipartConfigElement;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class RequestSizeLimitFilterPublicApiTest {

  @Test
  void publicConstructorConfiguresAllRequestLimits() throws Exception {
    RequestSizeLimitFilter filter =
        new RequestSizeLimitFilter(
            JacksonHelper.DEFAULT.mapper, 64L, 2, 1, 3L, new MultipartConfigElement("uploads"));
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/form");
    request.setContentType("application/x-www-form-urlencoded");
    request.setContent("name=abcd".getBytes(StandardCharsets.UTF_8));
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, (req, res) -> req.getParameterMap());

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  void publicConstructorAcceptsExplicitUploadLocation() {
    RequestSizeLimitFilter filter =
        new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper, 64L, 2, 1, 3L, "uploads");

    assertThat(filter).isNotNull();
  }
}
