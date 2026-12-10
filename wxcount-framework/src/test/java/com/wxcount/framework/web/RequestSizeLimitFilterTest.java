/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.web;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BusinessException;
import com.wxcount.common.exception.SystemException;
import com.wxcount.common.json.JacksonHelper;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("RequestSizeLimitFilter")
class RequestSizeLimitFilterTest {

  private static final long LIMIT = 8L;

  private final RequestSizeLimitFilter filter =
      new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper, LIMIT);

  @Test
  @DisplayName(
      "rejects a declared Content-Length above the limit before invoking the downstream chain")
  void declaredLengthOverLimitRejectsBeforeDownstream() throws Exception {
    MockHttpServletRequest request = request("123456789", 9L);
    MockHttpServletResponse response = new MockHttpServletResponse();
    AtomicBoolean invoked = new AtomicBoolean();

    filter.doFilter(request, response, (req, res) -> invoked.set(true));

    assertThat(invoked).isFalse();
    assertTooLargeResponse(response);
  }

  @Test
  @DisplayName("passes a declared Content-Length exactly at the limit with the body intact")
  void declaredLengthAtLimitPasses() throws Exception {
    MockHttpServletRequest request = request("12345678", 8L);
    MockHttpServletResponse response = new MockHttpServletResponse();
    AtomicBoolean invoked = new AtomicBoolean();

    filter.doFilter(
        request,
        response,
        (req, res) -> {
          invoked.set(true);
          res.getOutputStream().write(req.getInputStream().readAllBytes());
          ((HttpServletResponse) res).setStatus(MockHttpServletResponse.SC_OK);
        });

    assertThat(invoked).isTrue();
    assertThat(response.getStatus()).isEqualTo(MockHttpServletResponse.SC_OK);
    assertThat(response.getContentAsString()).isEqualTo("12345678");
  }

  @Test
  @DisplayName(
      "rejects a chunked body one byte above the limit and reads only one byte past the limit")
  void chunkedBodyOverLimitStopsAtFirstBytePastLimit() throws Exception {
    TrackingRequest tracking =
        new TrackingRequest("12345678901234567890".getBytes(StandardCharsets.UTF_8));
    MockHttpServletResponse response = new MockHttpServletResponse();
    AtomicBoolean invoked = new AtomicBoolean();

    filter.doFilter(tracking.request(), response, (req, res) -> invoked.set(true));

    assertThat(invoked).isFalse();
    assertThat(tracking.inputStream().bytesRead()).isEqualTo(9);
    assertTooLargeResponse(response);
  }

  @Test
  @DisplayName("passes a chunked body exactly at the limit with the body intact")
  void chunkedBodyAtLimitPasses() throws Exception {
    MockHttpServletRequest request = request("12345678", null);
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(
        request,
        response,
        (req, res) -> {
          res.getOutputStream().write(req.getInputStream().readAllBytes());
          ((HttpServletResponse) res).setStatus(MockHttpServletResponse.SC_OK);
        });

    assertThat(response.getStatus()).isEqualTo(MockHttpServletResponse.SC_OK);
    assertThat(response.getContentAsString()).isEqualTo("12345678");
  }

  @Test
  @DisplayName("counts UTF-8 bytes rather than characters when the downstream code uses getReader")
  void readerCountsUtf8BytesAtLimit() throws Exception {
    String body = "éééé";
    MockHttpServletRequest request = request(body, null);
    request.setCharacterEncoding(StandardCharsets.UTF_8.name());
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(
        request,
        response,
        (req, res) -> {
          res.getWriter().write(readAll(req.getReader()));
          ((HttpServletResponse) res).setStatus(MockHttpServletResponse.SC_OK);
        });

    assertThat(response.getStatus()).isEqualTo(MockHttpServletResponse.SC_OK);
    assertThat(response.getContentAsString()).isEqualTo(body);
  }

  @Test
  @DisplayName("rejects a getReader body whose UTF-8 bytes exceed the limit")
  void readerRejectsUtf8BytesOverLimit() throws Exception {
    String body = "ééééé";
    MockHttpServletRequest request = request(body, null);
    request.setCharacterEncoding(StandardCharsets.UTF_8.name());
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, (req, res) -> readAll(req.getReader()));

    assertTooLargeResponse(response);
  }

  @Test
  @DisplayName("rejects a chunked form body before downstream parameter parsing")
  void chunkedFormBodyCannotBypassLimit() throws Exception {
    MockHttpServletRequest request = request("name=" + "x".repeat(20), null);
    request.setContentType("application/x-www-form-urlencoded");
    request.setMethod("POST");
    MockHttpServletResponse response = new MockHttpServletResponse();
    AtomicBoolean invoked = new AtomicBoolean();

    filter.doFilter(request, response, (req, res) -> invoked.set(req.getParameter("name") != null));

    assertThat(invoked).isFalse();
    assertTooLargeResponse(response);
  }

  @Test
  @DisplayName("rejects a chunked multipart body before downstream part parsing")
  void chunkedMultipartBodyCannotBypassLimit() throws Exception {
    String body =
        "--boundary\r\nContent-Disposition: form-data; name=\"field\"\r\n\r\n"
            + "x".repeat(40)
            + "\r\n--boundary--\r\n";
    MockHttpServletRequest request = request(body, null);
    request.setContentType("multipart/form-data; boundary=boundary");
    request.setMethod("POST");
    MockHttpServletResponse response = new MockHttpServletResponse();
    AtomicBoolean invoked = new AtomicBoolean();

    filter.doFilter(
        request,
        response,
        (req, res) -> invoked.set(!((HttpServletRequest) req).getParts().isEmpty()));

    assertThat(invoked).isFalse();
    assertTooLargeResponse(response);
  }

  @Test
  @DisplayName("serves form parameters from the bounded cache without reading the original request")
  void formParametersComeFromCache() throws Exception {
    MockHttpServletRequest request = request("name=alice&tag=a&tag=b", null);
    request.setContentType("application/x-www-form-urlencoded");
    request.setQueryString("name=query");
    MockHttpServletResponse response = new MockHttpServletResponse();

    RequestSizeLimitFilter formFilter =
        new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper, 128L);
    formFilter.doFilter(
        request,
        response,
        (req, res) -> {
          res.getWriter().write(req.getParameter("name") + ":" + req.getParameter("missing"));
          res.getWriter().write(String.join(",", req.getParameterValues("tag")));
        });

    assertThat(response.getContentAsString()).isEqualTo("query:nulla,b");
  }

  @Test
  @DisplayName("GET without Content-Type parses query parameters normally")
  void getWithoutContentTypeParsesQueryParameters() throws Exception {
    MockHttpServletRequest request = request("", null);
    request.setMethod("GET");
    request.setContentType(null);
    request.setQueryString("name=alice&tag=a&tag=b");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(
        request,
        response,
        (req, res) ->
            res.getWriter()
                .write(req.getParameter("name") + ":" + req.getParameterValues("tag").length));

    assertThat(response.getContentAsString()).isEqualTo("alice:2");
  }

  @Test
  @DisplayName("setCharacterEncoding updates form decoding before parameters are read")
  void setCharacterEncodingUpdatesFormDecoding() throws Exception {
    MockHttpServletRequest request = request("name=%C3%A9", null);
    request.setContentType("application/x-www-form-urlencoded");
    BoundedRequestWrapper wrapper = new BoundedRequestWrapper(request, 128L);

    wrapper.setCharacterEncoding(StandardCharsets.UTF_8.name());

    assertThat(wrapper.getParameter("name")).isEqualTo("é");
    wrapper.cleanup();
  }

  @Test
  @DisplayName("setCharacterEncoding updates reader decoding before the reader is created")
  void setCharacterEncodingUpdatesReaderDecoding() throws Exception {
    BoundedRequestWrapper wrapper = new BoundedRequestWrapper(request("é", null), 128L);

    wrapper.setCharacterEncoding(StandardCharsets.UTF_8.name());

    assertThat(readAll(wrapper.getReader())).isEqualTo("é");
    wrapper.cleanup();
  }

  @Test
  @DisplayName("setCharacterEncoding updates the getter and null is ignored")
  void setCharacterEncodingUpdatesGetterAndIgnoresNull() throws Exception {
    BoundedRequestWrapper wrapper = new BoundedRequestWrapper(request("abc", null), 128L);
    wrapper.setCharacterEncoding(StandardCharsets.UTF_8.name());
    assertThat(wrapper.getCharacterEncoding()).isEqualTo(StandardCharsets.UTF_8.name());

    wrapper.setCharacterEncoding((String) null);
    assertThat(wrapper.getCharacterEncoding()).isEqualTo(StandardCharsets.UTF_8.name());
    wrapper.cleanup();
  }

  @Test
  @DisplayName("setCharacterEncoding after parameter parsing has no effect per Servlet contract")
  void setCharacterEncodingIsRejectedAfterParametersAreRead() throws Exception {
    MockHttpServletRequest request = request("name=alice", null);
    request.setContentType("application/x-www-form-urlencoded");
    BoundedRequestWrapper wrapper = new BoundedRequestWrapper(request, 128L);
    wrapper.getParameterMap();

    wrapper.setCharacterEncoding(StandardCharsets.UTF_16.name());

    assertThat(wrapper.getCharacterEncoding()).isEqualTo(StandardCharsets.UTF_8.name());
    wrapper.cleanup();
  }

  @Test
  @DisplayName("bad UTF-8 form body returns standard 400")
  void badUtf8FormBodyReturns400() throws Exception {
    MockHttpServletRequest request =
        new ChunkedMockRequest(new byte[] {'n', '=', (byte) 0xC3, (byte) 0x28}, null);
    request.setContentType("application/x-www-form-urlencoded");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, (req, res) -> req.getParameterMap());

    assertThat(response.getStatus()).isEqualTo(400);
    JsonNode body = JacksonHelper.readTree(response.getContentAsString());
    assertThat(body.path("code").asString()).isEqualTo("SYS-3007");
  }

  @Test
  @DisplayName("query and form share one parameter count budget")
  void queryAndFormShareParameterBudget() throws Exception {
    MockHttpServletRequest request = request("b=2&c=3", null);
    request.setContentType("application/x-www-form-urlencoded");
    request.setQueryString("a=1");
    RequestSizeLimitFilter limited =
        new RequestSizeLimitFilter(
            JacksonHelper.DEFAULT.mapper, 128L, 2, 50, new RequestCacheBudget(1024, 1));
    MockHttpServletResponse response = new MockHttpServletResponse();

    limited.doFilter(request, response, (req, res) -> req.getParameterMap());

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("multipart file count limit is enforced")
  void multipartFileCountLimitIsEnforced() throws Exception {
    String body =
        "--boundary\r\nContent-Disposition: form-data; name=\"a\"\r\n\r\n1\r\n--boundary\r\nContent-Disposition: form-data; name=\"b\"\r\n\r\n2\r\n--boundary--\r\n";
    BoundedRequestWrapper wrapper =
        new BoundedRequestWrapper(
            multipartRequest(body), 1024L, 1000, 1, new RequestCacheBudget(4096, 1));
    try {
      assertThatThrownBy(wrapper::getParts).isInstanceOf(BusinessException.class);
    } finally {
      wrapper.cleanup();
    }
  }

  @Test
  @DisplayName("Part.write resolves relative paths against MultipartConfig.location")
  void partWriteResolvesRelativePathAgainstMultipartLocation(@TempDir Path location)
      throws Exception {
    String body = multipartBody("value", "");
    MockHttpServletRequest request = multipartRequest(body);
    BoundedRequestWrapper wrapper =
        new BoundedRequestWrapper(
            request, null, 1024L, 1000, 50, new RequestCacheBudget(4096, 1), location.toString());
    try {
      wrapper.getPart("field").write("part.txt");
      assertThat(Files.readString(location.resolve("part.txt"))).isEqualTo("value");
    } finally {
      wrapper.cleanup();
    }
  }

  @Test
  @DisplayName("Part.write accepts absolute paths without MultipartConfig.location")
  void partWriteAcceptsAbsolutePath(@TempDir Path location) throws Exception {
    String body = multipartBody("value", "");
    BoundedRequestWrapper wrapper =
        new BoundedRequestWrapper(
            multipartRequest(body), 1024L, 1000, 50, new RequestCacheBudget(4096, 1));
    try {
      Path target = location.resolve("part.txt");
      wrapper.getPart("field").write(target.toString());
      assertThat(Files.readString(target)).isEqualTo("value");
    } finally {
      wrapper.cleanup();
    }
  }

  @Test
  @DisplayName("Part.write rejects relative paths without a reliable MultipartConfig.location")
  void partWriteRejectsRelativePathWithoutLocation() throws Exception {
    String body = multipartBody("value", "");
    BoundedRequestWrapper wrapper =
        new BoundedRequestWrapper(
            multipartRequest(body), 1024L, 1000, 50, new RequestCacheBudget(4096, 1));
    try {
      assertThatThrownBy(() -> wrapper.getPart("field").write("part.txt"))
          .isInstanceOf(RequestParameterException.class);
    } finally {
      wrapper.cleanup();
    }
  }

  @Test
  @DisplayName("disk budget exhaustion returns standard 503 before reading the body")
  void diskBudgetExhaustionReturns503() throws Exception {
    RequestCacheBudget budget = new RequestCacheBudget(1, 1);
    RequestSizeLimitFilter limited =
        new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper, 128L, 1000, 50, budget);
    TrackingRequest tracking = new TrackingRequest("12345678".getBytes(StandardCharsets.UTF_8));
    MockHttpServletResponse response = new MockHttpServletResponse();

    limited.doFilter(
        tracking.request(),
        response,
        (req, res) -> {
          throw new AssertionError("must not be called");
        });

    assertThat(response.getStatus()).isEqualTo(503);
    assertThat(tracking.inputStream().bytesRead()).isZero();
    JsonNode body = JacksonHelper.readTree(response.getContentAsString());
    assertThat(body.path("code").asString()).isEqualTo("SYS-3002");
  }

  @Test
  @DisplayName("a concurrent reservation never retries or deletes another active request cache")
  void concurrentReservationDoesNotDeleteActiveRequestCache() throws Exception {
    RequestCacheBudget budget = new RequestCacheBudget(20, 2);
    RequestSizeLimitFilter limited =
        new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper, 5L, 1000, 50, budget);
    CountDownLatch firstEntered = new CountDownLatch(1);
    CountDownLatch releaseFirst = new CountDownLatch(1);
    AtomicBoolean firstReleased = new AtomicBoolean();
    AtomicReference<BoundedRequestWrapper> firstRequest = new AtomicReference<>();
    ExecutorService executor = Executors.newSingleThreadExecutor();
    try {
      Future<?> first =
          executor.submit(
              () -> {
                try {
                  limited.doFilter(
                      request("12345", null),
                      new MockHttpServletResponse(),
                      (req, res) -> {
                        firstRequest.set((BoundedRequestWrapper) req);
                        firstEntered.countDown();
                        try {
                          if (!releaseFirst.await(5, TimeUnit.SECONDS)) {
                            throw new AssertionError("timed out waiting to release first request");
                          }
                        } catch (InterruptedException ex) {
                          Thread.currentThread().interrupt();
                          throw new AssertionError(
                              "interrupted while waiting to release first request", ex);
                        }
                      });
                } finally {
                  firstReleased.set(true);
                }
                return null;
              });
      assertThat(firstEntered.await(5, TimeUnit.SECONDS)).isTrue();
      Path firstDirectory = firstRequest.get().cacheDirectory();

      MockHttpServletResponse secondResponse = new MockHttpServletResponse();
      limited.doFilter(
          request("abcde", null),
          secondResponse,
          (req, res) -> {
            Path secondDirectory = ((BoundedRequestWrapper) req).cacheDirectory();
            assertThat(Files.exists(firstDirectory.resolve("body.tmp")))
                .as("B reservation must not delete A's active body")
                .isTrue();
            assertThat(Files.exists(secondDirectory.resolve("body.tmp"))).isTrue();
            assertThat(budget.snapshot().reservedBytes()).isEqualTo(20L);
            assertThat(budget.snapshot().activeRequests()).isEqualTo(2);
            assertThat(firstReleased).isFalse();
          });

      assertThat(secondResponse.getStatus()).isEqualTo(200);
      releaseFirst.countDown();
      first.get(5, TimeUnit.SECONDS);
    } finally {
      releaseFirst.countDown();
      executor.shutdownNow();
    }

    assertThat(budget.snapshot().reservedBytes()).isZero();
    assertThat(budget.snapshot().activeRequests()).isZero();
  }

  @Test
  @DisplayName("a later request retries failed cleanup and restores the exhausted budget")
  void laterRequestRetriesFailedCleanupAndRestoresBudget() throws Exception {
    RequestCacheBudget budget = new RequestCacheBudget(10, 1);
    RequestSizeLimitFilter limited =
        new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper, 5L, 1000, 50, budget);
    IOException cleanupFailure = new IOException("delete failed");

    try (MockedStatic<Files> files = mockStatic(Files.class, CALLS_REAL_METHODS)) {
      files
          .when(() -> Files.walk(any(Path.class)))
          .thenThrow(cleanupFailure)
          .thenThrow(cleanupFailure)
          .thenCallRealMethod();

      MockHttpServletResponse first = new MockHttpServletResponse();
      limited.doFilter(request("12345", null), first, (req, res) -> {});
      assertThat(first.getStatus()).isEqualTo(200);
      assertThat(budget.snapshot().reservedBytes()).isEqualTo(10L);
      assertThat(budget.snapshot().activeRequests()).isEqualTo(1);

      MockHttpServletResponse rejected = new MockHttpServletResponse();
      TrackingRequest unread = new TrackingRequest("12345".getBytes(StandardCharsets.UTF_8));
      limited.doFilter(unread.request(), rejected, (req, res) -> {});
      assertThat(rejected.getStatus()).isEqualTo(503);
      assertThat(unread.inputStream().bytesRead()).isZero();

      MockHttpServletResponse recovered = new MockHttpServletResponse();
      limited.doFilter(request("12345", null), recovered, (req, res) -> {});
      assertThat(recovered.getStatus()).isEqualTo(200);
    }

    assertThat(budget.snapshot().reservedBytes()).isZero();
    assertThat(budget.snapshot().activeRequests()).isZero();
    assertThat(budget.snapshot().cleanupFailures()).isEqualTo(2);
  }

  @Test
  @DisplayName("construction failure retains a retryable cleanup reservation")
  void constructionFailureRetainsRetryableCleanupReservation() throws Exception {
    RequestCacheBudget budget = new RequestCacheBudget(16, 1);
    RequestSizeLimitFilter limited =
        new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper, 5L, 1000, 50, budget);
    IOException cleanupFailure = new IOException("delete failed");

    try (MockedStatic<Files> files = mockStatic(Files.class, CALLS_REAL_METHODS)) {
      files.when(() -> Files.walk(any(Path.class))).thenThrow(cleanupFailure).thenCallRealMethod();

      MockHttpServletResponse oversized = new MockHttpServletResponse();
      limited.doFilter(request("123456", null), oversized, (req, res) -> {});
      assertThat(oversized.getStatus()).isEqualTo(413);
      assertThat(budget.snapshot().reservedBytes()).isEqualTo(10L);
      assertThat(budget.snapshot().activeRequests()).isEqualTo(1);

      MockHttpServletResponse recovered = new MockHttpServletResponse();
      limited.doFilter(request("12345", null), recovered, (req, res) -> {});
      assertThat(recovered.getStatus()).isEqualTo(200);
    }

    assertThat(budget.snapshot().reservedBytes()).isZero();
    assertThat(budget.snapshot().activeRequests()).isZero();
    assertThat(budget.snapshot().cleanupFailures()).isEqualTo(1);
  }

  @Test
  @DisplayName("query parameters always use strict UTF-8 regardless of body encoding")
  void queryParametersAlwaysUseUtf8() throws Exception {
    MockHttpServletRequest request = request("", null);
    request.setQueryString("name=%C3%A9");
    BoundedRequestWrapper wrapper = new BoundedRequestWrapper(request, 128L);
    wrapper.setCharacterEncoding(StandardCharsets.UTF_16.name());

    assertThat(wrapper.getParameter("name")).isEqualTo("é");
    wrapper.cleanup();
  }

  @Test
  @DisplayName("URL encoded field above configured byte limit returns 400")
  void urlEncodedFieldByteLimitReturns400() throws Exception {
    MockHttpServletRequest request = request("name=abcde", null);
    request.setContentType("application/x-www-form-urlencoded");
    RequestSizeLimitFilter limited =
        new RequestSizeLimitFilter(
            JacksonHelper.DEFAULT.mapper, 128L, 1000, 50, new RequestCacheBudget(4096, 1), 4L);
    MockHttpServletResponse response = new MockHttpServletResponse();

    limited.doFilter(request, response, (req, res) -> req.getParameterMap());

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("multipart empty field name returns 400")
  void multipartEmptyFieldNameReturns400() throws Exception {
    String body =
        "--boundary\r\nContent-Disposition: form-data; name=\"\"\r\n\r\nvalue\r\n--boundary--\r\n";
    MockHttpServletResponse response = new MockHttpServletResponse();
    RequestSizeLimitFilter multipartFilter =
        new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper, 1024L);

    multipartFilter.doFilter(multipartRequest(body), response, (req, res) -> req.getParameterMap());

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("multipart invalid UTF-8 field returns 400")
  void multipartInvalidUtf8FieldReturns400() throws Exception {
    byte[] body =
        ("--boundary\r\nContent-Disposition: form-data; name=\"field\"\r\n\r\n" + "x")
            .getBytes(StandardCharsets.UTF_8);
    byte[] invalid = new byte[body.length + 1];
    System.arraycopy(body, 0, invalid, 0, body.length);
    invalid[body.length] = (byte) 0xC3;
    byte[] suffix = "\r\n--boundary--\r\n".getBytes(StandardCharsets.UTF_8);
    byte[] requestBody = new byte[invalid.length + suffix.length];
    System.arraycopy(invalid, 0, requestBody, 0, invalid.length);
    System.arraycopy(suffix, 0, requestBody, invalid.length, suffix.length);
    MockHttpServletRequest request = new ChunkedMockRequest(requestBody, null);
    request.setContentType("multipart/form-data; boundary=boundary");
    MockHttpServletResponse response = new MockHttpServletResponse();
    RequestSizeLimitFilter multipartFilter =
        new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper, 1024L);

    multipartFilter.doFilter(request, response, (req, res) -> req.getParameterMap());

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("multipart field size is checked before getString")
  void multipartFieldSizeLimitReturns400() throws Exception {
    String body = multipartBody("abcdef", "");
    RequestSizeLimitFilter limited =
        new RequestSizeLimitFilter(
            JacksonHelper.DEFAULT.mapper, 1024L, 1000, 50, new RequestCacheBudget(4096, 1), 5L);
    MockHttpServletResponse response = new MockHttpServletResponse();

    limited.doFilter(multipartRequest(body), response, (req, res) -> req.getParameterMap());

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("multipart exactly at the limit succeeds and exposes fields through the Servlet API")
  void multipartExactlyAtLimitSucceeds() throws Exception {
    String body = multipartBody("value", "");
    long limit = body.getBytes(StandardCharsets.UTF_8).length;
    MockHttpServletRequest request = request(body, null);
    request.setContentType("multipart/form-data; boundary=boundary");
    MockHttpServletResponse response = new MockHttpServletResponse();
    RequestSizeLimitFilter exactFilter =
        new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper, limit);

    exactFilter.doFilter(
        request,
        response,
        (req, res) -> {
          HttpServletRequest servletRequest = (HttpServletRequest) req;
          Part part = servletRequest.getPart("field");
          res.getWriter().write(servletRequest.getParameter("field") + ":" + part.getSize());
        });

    assertThat(response.getStatus()).isEqualTo(200);
    assertThat(response.getContentAsString()).isEqualTo("value:5");
  }

  @Test
  @DisplayName("multipart content containing a boundary prefix is not truncated")
  void multipartBoundaryPrefixInsideContentIsPreserved() throws Exception {
    String content = "abc--boundary-prefix\r\nstill-content";
    String body = multipartBody(content, "");
    BoundedRequestWrapper wrapper =
        new BoundedRequestWrapper(
            multipartRequest(body), body.getBytes(StandardCharsets.UTF_8).length);
    try {
      Part part = wrapper.getPart("field");
      assertThat(new String(part.getInputStream().readAllBytes(), StandardCharsets.UTF_8))
          .isEqualTo(content);
    } finally {
      wrapper.cleanup();
    }
  }

  @Test
  @DisplayName("multipart Part preserves multiple values of a non-sensitive header")
  void multipartPartPreservesMultipleHeaderValues() throws Exception {
    String body = multipartBody("value", "X-Tag: one\r\nX-Tag: two\r\n");
    BoundedRequestWrapper wrapper =
        new BoundedRequestWrapper(
            multipartRequest(body), body.getBytes(StandardCharsets.UTF_8).length);
    try {
      assertThat(wrapper.getPart("field").getHeaders("X-Tag")).containsExactly("one", "two");
    } finally {
      wrapper.cleanup();
    }
  }

  @Test
  @DisplayName("duplicate single-value sensitive multipart headers are rejected")
  void duplicateSensitiveMultipartHeaderIsRejected() throws Exception {
    String body =
        multipartBody("value", "Content-Type: text/plain\r\nContent-Type: application/json\r\n");
    BoundedRequestWrapper wrapper =
        new BoundedRequestWrapper(
            multipartRequest(body), body.getBytes(StandardCharsets.UTF_8).length);
    try {
      assertThatThrownBy(wrapper::getParts).isInstanceOf(BusinessException.class);
    } finally {
      wrapper.cleanup();
    }
  }

  @Test
  @DisplayName("body cache and disk-backed part files are deleted by request cleanup")
  void multipartTemporaryFilesAreCleanedUp() throws Exception {
    String body = multipartBody("x".repeat(70 * 1024), "");
    BoundedRequestWrapper wrapper =
        new BoundedRequestWrapper(
            multipartRequest(body), body.getBytes(StandardCharsets.UTF_8).length);
    Path cacheDirectory = wrapper.cacheDirectory();
    Part part = wrapper.getPart("field");
    Path partFile = ((CommonsPart) part).storagePath();

    assertThat(Files.isDirectory(cacheDirectory)).isTrue();
    assertThat(Files.isRegularFile(partFile)).isTrue();

    wrapper.cleanup();

    assertThat(Files.exists(cacheDirectory)).isFalse();
    assertThat(Files.exists(partFile)).isFalse();
  }

  private static MockHttpServletRequest multipartRequest(String body) {
    MockHttpServletRequest request = request(body, null);
    request.setContentType("multipart/form-data; boundary=boundary");
    return request;
  }

  private static String multipartBody(String content, String extraHeaders) {
    return "--boundary\r\nContent-Disposition: form-data; name=\"field\"\r\n"
        + extraHeaders
        + "\r\n"
        + content
        + "\r\n--boundary--\r\n";
  }

  @Test
  @DisplayName("batch reads never write bytes beyond the remaining limit into the caller array")
  void batchReadDoesNotWritePastRemainingLimit() throws Exception {
    BoundedRequestWrapper wrapper = new BoundedRequestWrapper(request("12345678", null), LIMIT);
    byte[] allowed = wrapper.getInputStream().readNBytes((int) LIMIT);
    assertThat(allowed).containsExactly("12345678".getBytes(StandardCharsets.UTF_8));

    byte[] target = "????????".getBytes(StandardCharsets.UTF_8);
    assertThat(wrapper.getInputStream().read(target, 0, target.length)).isEqualTo(-1);
    assertThat(target).containsExactly("????????".getBytes(StandardCharsets.UTF_8));
    wrapper.cleanup();
  }

  @Test
  @DisplayName("writes JSON 413 through an output stream already opened before the filter")
  void uncommittedOutputStreamResponseGetsJsonError() throws Exception {
    MockHttpServletRequest request = request("123456789", null);
    MockHttpServletResponse response = new MockHttpServletResponse();
    response.getOutputStream().write('x');

    filter.doFilter(
        request,
        response,
        (req, res) -> {
          throw new AssertionError("must not be called");
        });

    assertTooLargeResponse(response);
  }

  @Test
  @DisplayName("writes JSON 413 through a writer already opened before the filter")
  void uncommittedWriterResponseGetsJsonError() throws Exception {
    MockHttpServletRequest request = request("123456789", null);
    MockHttpServletResponse response = new MockHttpServletResponse();
    response.getWriter().write("partial");

    filter.doFilter(
        request,
        response,
        (req, res) -> {
          throw new AssertionError("must not be called");
        });

    assertTooLargeResponse(response);
  }

  @Test
  @DisplayName("closes an already committed response instead of overwriting the partial response")
  void committedResponseIsClosedWithoutOverwritingIt() throws Exception {
    MockHttpServletRequest request = request("123456789", null);
    TrackingResponse response = new TrackingResponse();
    response.setStatus(MockHttpServletResponse.SC_OK);
    response.getOutputStream().write("partial".getBytes(StandardCharsets.UTF_8));
    response.flushBuffer();
    response.setCommitted(true);

    filter.doFilter(
        request,
        response,
        (req, res) -> {
          throw new AssertionError("must not be called");
        });

    assertThat(response.isCommitted()).isTrue();
    assertThat(response.closeCalls()).isEqualTo(1);
    assertThat(response.getStatus()).isEqualTo(MockHttpServletResponse.SC_OK);
    assertThat(response.getContentAsString()).isEqualTo("partial");
  }

  @Test
  @DisplayName("closes an already committed response when Content-Length alone exceeds the limit")
  void committedResponseIsClosedForDeclaredLengthOverLimit() throws Exception {
    MockHttpServletRequest request = request("123456789", 9L);
    TrackingResponse response = new TrackingResponse();
    response.setStatus(MockHttpServletResponse.SC_OK);
    response.flushBuffer();
    response.setCommitted(true);

    filter.doFilter(
        request,
        response,
        (req, res) -> {
          throw new AssertionError("must not be called");
        });

    assertThat(response.closeCalls()).isEqualTo(1);
    assertThat(response.getContentAsString()).isEmpty();
  }

  @Test
  @DisplayName("rejects a limit whose body-plus-parts reservation would overflow")
  void rejectsOverflowingLimit() {
    assertThatThrownBy(
            () -> new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper, Long.MAX_VALUE))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  @DisplayName("cleanup failure after pre-read overflow is suppressed and the response remains 413")
  void cleanupFailureDoesNotReplaceRequestTooLargeResponse() throws Exception {
    MockHttpServletRequest request = request("123456789", null);
    MockHttpServletResponse response = new MockHttpServletResponse();
    IOException cleanupFailure = new IOException("cleanup failed");

    try (MockedStatic<java.nio.file.Files> files =
        mockStatic(java.nio.file.Files.class, CALLS_REAL_METHODS)) {
      files.when(() -> java.nio.file.Files.walk(any(Path.class))).thenThrow(cleanupFailure);
      filter.doFilter(
          request,
          response,
          (req, res) -> {
            throw new AssertionError("must not be called");
          });
    }

    assertTooLargeResponse(response);
  }

  @Test
  @DisplayName("rejects a negative configured limit")
  void negativeLimitIsRejected() {
    assertThatThrownBy(() -> new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper, -1L))
        .isInstanceOf(BusinessException.class)
        .hasMessage("Invalid request limit configuration");
  }

  @Test
  @DisplayName("propagates downstream failures unrelated to the request size limit")
  void unrelatedDownstreamFailureIsPropagated() {
    BusinessException failure =
        new BusinessException(SystemErrorCode.INVALID_ARGUMENT, "downstream failure");
    MockHttpServletRequest request = request("12345678", 8L);

    assertThatThrownBy(
            () ->
                filter.doFilter(
                    request,
                    new MockHttpServletResponse(),
                    (req, res) -> {
                      throw failure;
                    }))
        .isSameAs(failure);
  }

  @Test
  @DisplayName("recognizes a request-body-too-large exception wrapped by the downstream chain")
  void wrappedRequestTooLargeIsMappedTo413() throws Exception {
    MockHttpServletRequest request = request("123456789", null);
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(
        request,
        response,
        (req, res) -> {
          throw new ServletException(
              new RequestBodyTooLargeException("Request body exceeds the 8-byte limit"));
        });

    assertTooLargeResponse(response);
  }

  @Test
  @DisplayName(
      "closes a committed response through its writer when the output stream is unavailable")
  void committedWriterResponseIsClosed() throws Exception {
    MockHttpServletRequest request = request("123456789", 9L);
    MockHttpServletResponse response = new MockHttpServletResponse();
    response.getWriter().write("partial");
    response.setCommitted(true);

    filter.doFilter(
        request,
        response,
        (req, res) -> {
          throw new AssertionError("must not be called");
        });

    assertThat(response.getContentAsString()).isEqualTo("partial");
  }

  @Test
  @DisplayName("does not mask the original failure when closing a committed response fails")
  void committedResponseCloseFailureIsLogged() throws Exception {
    MockHttpServletRequest request = request("123456789", 9L);
    HttpServletResponse response = mock(HttpServletResponse.class);
    ServletOutputStream outputStream = mock(ServletOutputStream.class);
    when(response.isCommitted()).thenReturn(true);
    when(response.getOutputStream()).thenReturn(outputStream);
    doThrow(new IOException("close failed")).when(outputStream).close();

    filter.doFilter(
        request,
        response,
        (req, res) -> {
          throw new AssertionError("must not be called");
        });

    verify(outputStream).close();
  }

  @Test
  @DisplayName("logs WARN when a writer-backed committed response fails to close")
  void committedWriterCloseFailureLogsWarning() throws Exception {
    MockHttpServletRequest request = request("123456789", 9L);
    HttpServletResponse response = mock(HttpServletResponse.class);
    PrintWriter writer = mock(PrintWriter.class);
    when(response.isCommitted()).thenReturn(true);
    when(response.getOutputStream()).thenThrow(new IllegalStateException("writer in use"));
    when(response.getWriter()).thenReturn(writer);
    doThrow(new IOException("writer close failed")).when(writer).close();
    Logger logger = (Logger) LoggerFactory.getLogger(RequestSizeLimitFilter.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    try {
      filter.doFilter(
          request,
          response,
          (req, res) -> {
            throw new AssertionError("must not be called");
          });

      verify(writer).close();
      assertThat(appender.list)
          .anySatisfy(
              event -> {
                assertThat(event.getLevel()).isEqualTo(Level.WARN);
                assertThat(event.getFormattedMessage())
                    .contains("Failed to close oversized request response");
              });
    } finally {
      logger.detachAppender(appender);
      appender.stop();
    }
  }

  @Test
  @DisplayName("logs WARN when a committed response fails to close for an oversized raw body")
  void committedRawBodyCloseFailureLogsWarning() throws Exception {
    MockHttpServletRequest request = request("123456789", null);
    HttpServletResponse response = mock(HttpServletResponse.class);
    ServletOutputStream outputStream = mock(ServletOutputStream.class);
    when(response.isCommitted()).thenReturn(true);
    when(response.getOutputStream()).thenReturn(outputStream);
    doThrow(new IOException("stream close failed")).when(outputStream).close();
    Logger logger = (Logger) LoggerFactory.getLogger(RequestSizeLimitFilter.class);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    try {
      filter.doFilter(
          request,
          response,
          (req, res) -> {
            throw new AssertionError("must not be called");
          });

      verify(outputStream).close();
      assertThat(appender.list)
          .anySatisfy(
              event -> {
                assertThat(event.getLevel()).isEqualTo(Level.WARN);
                assertThat(event.getFormattedMessage())
                    .contains("Failed to close oversized request response");
              });
    } finally {
      logger.detachAppender(appender);
      appender.stop();
    }
  }

  @Test
  @DisplayName("fails explicitly when the standard error response cannot be serialized")
  void serializationFailureIsNotHidden() {
    ObjectMapper mapper = mock(ObjectMapper.class);
    JacksonException failure = mock(JacksonException.class);
    when(mapper.writeValueAsString(any())).thenThrow(failure);
    RequestSizeLimitFilter failingFilter = new RequestSizeLimitFilter(mapper, LIMIT);

    assertThatThrownBy(
            () ->
                failingFilter.doFilter(
                    request("123456789", 9L),
                    new MockHttpServletResponse(),
                    (req, res) -> {
                      throw new AssertionError("must not be called");
                    }))
        .isInstanceOf(SystemException.class)
        .hasCause(failure);
  }

  @Test
  @DisplayName("uses 64 MiB as the production default limit")
  void productionDefaultIs64MiB() {
    RequestSizeLimitFilter defaultFilter = new RequestSizeLimitFilter(JacksonHelper.DEFAULT.mapper);

    assertThat(defaultFilter.maxBodyBytes()).isEqualTo(64L * 1024 * 1024);
  }

  @Test
  @DisplayName("rejects a negative wrapper limit")
  void wrapperNegativeLimitIsRejected() {
    assertThatThrownBy(() -> new BoundedRequestWrapper(request("", null), -1L))
        .isInstanceOf(BusinessException.class)
        .hasMessage("Invalid request limit configuration");
  }

  @Test
  @DisplayName("enforces the servlet contract between getReader and getInputStream")
  void wrapperEnforcesReaderAndInputStreamExclusivity() throws Exception {
    BoundedRequestWrapper readerFirst = new BoundedRequestWrapper(request("abc", null), LIMIT);
    Reader reader = readerFirst.getReader();

    assertThat(readerFirst.getReader()).isSameAs(reader);
    assertThatThrownBy(readerFirst::getInputStream).isInstanceOf(BusinessException.class);

    BoundedRequestWrapper streamFirst = new BoundedRequestWrapper(request("abc", null), LIMIT);
    streamFirst.getInputStream();
    assertThatThrownBy(streamFirst::getReader).isInstanceOf(BusinessException.class);
  }

  @Test
  @DisplayName("defaults getReader to UTF-8 when the request declares no character encoding")
  void wrapperReaderDefaultsToUtf8() throws Exception {
    MockHttpServletRequest request = request("abc", null);
    request.setCharacterEncoding((String) null);
    BoundedRequestWrapper wrapper = new BoundedRequestWrapper(request, LIMIT);

    assertThat(readAll(wrapper.getReader())).isEqualTo("abc");
  }

  @Test
  @DisplayName("delegates synchronous stream state and rejects non-blocking listeners")
  void wrapperExposesSynchronousStreamState() throws Exception {
    BoundedRequestWrapper wrapper = new BoundedRequestWrapper(request("", null), LIMIT);
    ServletInputStream inputStream = wrapper.getInputStream();

    assertThat(inputStream.isFinished()).isTrue();
    assertThat(inputStream.isReady()).isTrue();
    assertThat(inputStream.read()).isEqualTo(-1);
    assertThatThrownBy(() -> inputStream.setReadListener(null)).isInstanceOf(SystemException.class);
  }

  private static MockHttpServletRequest request(String body, Long contentLength) {
    return new ChunkedMockRequest(body.getBytes(StandardCharsets.UTF_8), contentLength);
  }

  private static String readAll(Reader reader) throws IOException {
    StringBuilder result = new StringBuilder();
    char[] buffer = new char[4];
    int count;
    while ((count = reader.read(buffer)) != -1) {
      result.append(buffer, 0, count);
    }
    return result.toString();
  }

  private static void assertTooLargeResponse(MockHttpServletResponse response) throws IOException {
    assertThat(response.getStatus()).isEqualTo(MockHttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
    assertThat(response.getContentType()).startsWith("application/json");
    JsonNode body = JacksonHelper.readTree(response.getContentAsString());
    assertThat(body.path("code").asString()).isEqualTo("SYS-3007");
    assertThat(body.path("message").asString()).isEqualTo("Request body exceeds the 8-byte limit");
    assertThat(body.path("messageKey").asString()).isEqualTo("sys.invalid_argument");
  }

  private record TrackingRequest(MockHttpServletRequest request) {

    private TrackingRequest(byte[] body) {
      this(new ChunkedMockRequest(body));
    }

    private TrackingServletInputStream inputStream() {
      return ((ChunkedMockRequest) request).inputStream;
    }
  }

  private static final class ChunkedMockRequest extends MockHttpServletRequest {

    private final TrackingServletInputStream inputStream;

    private ChunkedMockRequest(byte[] body) {
      this(body, null);
    }

    private ChunkedMockRequest(byte[] body, Long contentLength) {
      super("POST", "/api/test");
      setContent(body);
      if (contentLength != null) {
        addHeader("Content-Length", contentLength.toString());
      }
      addHeader("Transfer-Encoding", "chunked");
      inputStream = new TrackingServletInputStream(body);
    }

    @Override
    public long getContentLengthLong() {
      String contentLength = getHeader("Content-Length");
      return contentLength == null ? -1L : Long.parseLong(contentLength);
    }

    @Override
    public ServletInputStream getInputStream() {
      return inputStream;
    }
  }

  private static final class TrackingServletInputStream extends ServletInputStream {

    private final ByteArrayInputStream delegate;
    private final AtomicInteger bytesRead = new AtomicInteger();

    private TrackingServletInputStream(byte[] body) {
      delegate = new ByteArrayInputStream(body);
    }

    @Override
    public int read() throws IOException {
      int value = delegate.read();
      if (value != -1) {
        bytesRead.incrementAndGet();
      }
      return value;
    }

    @Override
    public int read(byte[] bytes, int offset, int length) throws IOException {
      int count = delegate.read(bytes, offset, length);
      if (count > 0) {
        bytesRead.addAndGet(count);
      }
      return count;
    }

    int bytesRead() {
      return bytesRead.get();
    }

    @Override
    public boolean isFinished() {
      return delegate.available() == 0;
    }

    @Override
    public boolean isReady() {
      return true;
    }

    @Override
    public void setReadListener(ReadListener readListener) {
      throw new UnsupportedOperationException(
          "Synchronous test stream does not support ReadListener");
    }
  }

  private static final class TrackingResponse extends MockHttpServletResponse {

    private final AtomicInteger closeCalls = new AtomicInteger();
    private TrackingServletOutputStream outputStream;

    @Override
    public ServletOutputStream getOutputStream() {
      if (outputStream == null) {
        outputStream = new TrackingServletOutputStream(super.getOutputStream(), closeCalls);
      }
      return outputStream;
    }

    int closeCalls() {
      return closeCalls.get();
    }
  }

  private static final class TrackingServletOutputStream extends ServletOutputStream {

    private final ServletOutputStream delegate;
    private final AtomicInteger closeCalls;

    private TrackingServletOutputStream(ServletOutputStream delegate, AtomicInteger closeCalls) {
      this.delegate = delegate;
      this.closeCalls = closeCalls;
    }

    @Override
    public void write(int value) throws IOException {
      delegate.write(value);
    }

    @Override
    public void write(byte[] bytes, int offset, int length) throws IOException {
      delegate.write(bytes, offset, length);
    }

    @Override
    public void flush() throws IOException {
      delegate.flush();
    }

    @Override
    public void close() throws IOException {
      closeCalls.incrementAndGet();
      delegate.close();
    }

    @Override
    public boolean isReady() {
      return true;
    }

    @Override
    public void setWriteListener(WriteListener writeListener) {
      throw new UnsupportedOperationException(
          "Synchronous test stream does not support WriteListener");
    }
  }
}
