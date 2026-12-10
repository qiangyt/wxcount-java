/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.json.JacksonHelper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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

@DisplayName("GlobalExceptionHandler - Validation")
class GlobalExceptionHandlerValidationTest {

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
  @DisplayName(
      "@Valid body violating @NotBlank → 400 + code=WXCOUNT-4000 + details contain the field error")
  void blankField_returnsValidationErrorCode() throws Exception {
    mockMvc
        .perform(
            post("/stub/echo")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\",\"age\":18}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("WXCOUNT-4000"))
        .andExpect(jsonPath("$.args[0]").value(org.hamcrest.Matchers.containsString("name")));
  }

  @Test
  @DisplayName("@Valid body violating @Min → 400 + details contain the age field")
  void minField_returnsValidationErrorCode() throws Exception {
    mockMvc
        .perform(
            post("/stub/echo")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"ok\",\"age\":-1}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("WXCOUNT-4000"))
        .andExpect(jsonPath("$.args[0]").value(org.hamcrest.Matchers.containsString("age")));
  }

  @Test
  @DisplayName("valid body does not trigger the validation handler, returns 200")
  void validBody_passesThrough() throws Exception {
    mockMvc
        .perform(
            post("/stub/echo")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"ok\",\"age\":18}"))
        .andExpect(status().isOk());
  }

  @RestController
  @RequestMapping(value = "/stub", produces = MediaType.APPLICATION_JSON_VALUE)
  static class StubController {

    @PostMapping("/echo")
    String echo(@Valid @RequestBody EchoDto dto) {
      return "ok";
    }
  }

  static class EchoDto {
    @NotBlank private String name;

    @Min(0)
    private int age;

    public String getName() {
      return name;
    }

    public void setName(String name) {
      this.name = name;
    }

    public int getAge() {
      return age;
    }

    public void setAge(int age) {
      this.age = age;
    }
  }
}
