/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.json.JacksonHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("GlobalExceptionHandler - MessageNotReadable")
class GlobalExceptionHandlerMessageNotReadableTest {

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    FrameworkExceptionProperties props = new FrameworkExceptionProperties();
    mockMvc =
        MockMvcBuilders.standaloneSetup(new StubController())
            .setControllerAdvice(
                new GlobalExceptionHandler(JacksonHelper.DEFAULT, props, null, null))
            .build();
  }

  @Test
  @DisplayName("POST without body → 400 + code=SYS-3007")
  void missingBody_returnsInvalidArgument() throws Exception {
    mockMvc
        .perform(post("/stub/echo").contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("SYS-3007"))
        .andExpect(jsonPath("$.messageKey").value("sys.invalid_argument"));
  }

  @Test
  @DisplayName("POST  malformed JSON → 400 + code=SYS-3007")
  void malformedJson_returnsInvalidArgument() throws Exception {
    mockMvc
        .perform(
            post("/stub/echo").contentType(MediaType.APPLICATION_JSON).content("{not valid json"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("SYS-3007"))
        .andExpect(jsonPath("$.messageKey").value("sys.invalid_argument"));
  }

  @RestController
  @RequestMapping(value = "/stub", produces = MediaType.APPLICATION_JSON_VALUE)
  static class StubController {

    @PostMapping("/echo")
    String echo(@RequestBody EchoDto dto) {
      return "ok";
    }
  }

  static class EchoDto {
    private String name;

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }
  }
}
