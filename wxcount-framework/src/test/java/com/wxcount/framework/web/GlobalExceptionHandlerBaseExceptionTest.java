/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import com.wxcount.common.error.ErrorCode;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.ConflictException;
import com.wxcount.common.exception.ForbiddenException;
import com.wxcount.common.exception.InternalErrorException;
import com.wxcount.common.exception.NotFoundException;
import com.wxcount.common.exception.UnauthorizedException;
import com.wxcount.common.json.JacksonHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("GlobalExceptionHandler - BaseException")
class GlobalExceptionHandlerBaseExceptionTest {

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
  @DisplayName("NotFoundException → 404 + ErrorResponse")
  void notFound() throws Exception {
    mockMvc
        .perform(get("/stub/not-found"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("DEV-4041"))
        .andExpect(jsonPath("$.message").value("test.stub"));
  }

  @Test
  @DisplayName("InternalErrorException → 500 + ErrorResponse code=SYS-3001")
  void internalError() throws Exception {
    mockMvc
        .perform(get("/stub/internal"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.code").value("SYS-3001"));
  }

  @Test
  @DisplayName("ForbiddenException → 403 + ErrorResponse")
  void forbidden() throws Exception {
    mockMvc
        .perform(get("/stub/forbidden"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("DEV-4031"));
  }

  @Test
  @DisplayName("UnauthorizedException → 401 + ErrorResponse")
  void unauthorized() throws Exception {
    mockMvc
        .perform(get("/stub/unauthorized"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("DEV-4011"));
  }

  @Test
  @DisplayName("ConflictException → 409 + ErrorResponse")
  void conflict() throws Exception {
    mockMvc
        .perform(get("/stub/conflict"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("DEV-4091"));
  }

  @RestController
  @RequestMapping(value = "/stub", produces = MediaType.APPLICATION_JSON_VALUE)
  static class StubController {

    @GetMapping("/not-found")
    void notFound() {
      throw new NotFoundException(stubCode("DEV-4041", "not found demo", 404));
    }

    @GetMapping("/internal")
    void internal() {
      throw new InternalErrorException(SystemErrorCode.INTERNAL_ERROR);
    }

    @GetMapping("/forbidden")
    void forbidden() {
      throw new ForbiddenException(stubCode("DEV-4031", "forbidden demo", 403));
    }

    @GetMapping("/unauthorized")
    void unauthorized() {
      throw new UnauthorizedException(stubCode("DEV-4011", "unauthorized demo", 401));
    }

    @GetMapping("/conflict")
    void conflict() {
      throw new ConflictException(stubCode("DEV-4091", "conflict demo", 409));
    }

    private static ErrorCode stubCode(String code, String message, int httpStatus) {
      return new ErrorCode() {
        @Override
        public String code() {
          return code;
        }

        @Override
        public String messageKey() {
          return "test.stub";
        }

        @Override
        public int httpStatus() {
          return httpStatus;
        }

        @Override
        public String modulePrefix() {
          return "DEV";
        }

        @Override
        public int sequence() {
          return 1;
        }
      };
    }
  }
}
