/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.easydoc;

import com.wxcount.common.json.JacksonHelper;
import com.wxcount.common.misc.DurationHelper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import tools.jackson.databind.JsonNode;

@SuppressWarnings("PMD.ExceptionAsFlowControl")
@Slf4j
public class EasyDocClient implements EasyDocConstants {

  private final CloseableHttpClient httpClient;
  private final EasyDocProperties props;

  public EasyDocClient(CloseableHttpClient httpClient, EasyDocProperties props) {
    this.httpClient = httpClient;
    this.props = props;
  }

  public String submit(byte[] fileBytes, String fileName, String mode) {
    long startNanos = System.nanoTime();

    HttpPost request = new HttpPost(props.getBaseUrl() + SUBMIT_PATH);
    request.setHeader(HEADER_API_KEY, props.getApiKey());
    request.setEntity(
        MultipartEntityBuilder.create()
            .addBinaryBody("files", fileBytes, ContentType.APPLICATION_PDF, fileName)
            .addTextBody("mode", mode, ContentType.TEXT_PLAIN.withCharset(StandardCharsets.UTF_8))
            .build());

    try {
      String taskId =
          httpClient.execute(
              request,
              response -> {
                int status = response.getCode();
                if (status >= 400) {
                  throw classifyHttpError("submit", status, readErrorBody(response.getEntity()));
                }
                JsonNode root = JacksonHelper.readTree(readBody(response.getEntity()));
                return root.path("data").path("task_id").asString();
              });
      log.info(
          "[easydoc] submit file={}, bytes={}, mode={}, took={}ms, taskId={}",
          fileName,
          fileBytes.length,
          mode,
          DurationHelper.elapsedMillis(startNanos),
          taskId);
      return taskId;
    } catch (EasyDocException e) {

      log.warn(
          "[easydoc] submit failed file={}, mode={}, permanent={}, took={}ms, reason={}",
          fileName,
          mode,
          e.isPermanent(),
          DurationHelper.elapsedMillis(startNanos),
          e.getMessage());
      throw e;
    } catch (IOException e) {
      log.warn(
          "[easydoc] submit network error file={}, mode={}, took={}ms, reason={}",
          fileName,
          mode,
          DurationHelper.elapsedMillis(startNanos),
          e.getMessage());
      throw new EasyDocException("EasyDoc submit network error: " + e.getMessage(), e);
    }
  }

  public EasyDocPollResult poll(String taskId) {
    long startNanos = System.nanoTime();
    HttpGet request = new HttpGet(props.getBaseUrl() + POLL_PATH_PREFIX + taskId);
    request.setHeader(HEADER_API_KEY, props.getApiKey());

    try {
      EasyDocPollResult result =
          httpClient.execute(
              request,
              response -> {
                int status = response.getCode();
                if (status >= 400) {
                  throw classifyHttpError("poll", status, readErrorBody(response.getEntity()));
                }
                JsonNode data = JacksonHelper.readTree(readBody(response.getEntity())).path("data");
                String taskStatus = data.path("status").asString();

                JsonNode results = data.path("results");
                return new EasyDocPollResult(taskStatus, results.isMissingNode() ? null : results);
              });
      log.info(
          "[easydoc] poll taskId={}, took={}ms, status={}",
          taskId,
          DurationHelper.elapsedMillis(startNanos),
          result.status());
      return result;
    } catch (EasyDocException e) {
      log.warn(
          "[easydoc] poll failed taskId={}, permanent={}, took={}ms, reason={}",
          taskId,
          e.isPermanent(),
          DurationHelper.elapsedMillis(startNanos),
          e.getMessage());
      throw e;
    } catch (IOException e) {
      log.warn(
          "[easydoc] poll network error taskId={}, took={}ms, reason={}",
          taskId,
          DurationHelper.elapsedMillis(startNanos),
          e.getMessage());
      throw new EasyDocException("EasyDoc poll network error: " + e.getMessage(), e);
    }
  }

  public static EasyDocException classifyHttpError(String op, int status, String body) {
    String detail = "EasyDoc " + op + " HTTP " + status + ": " + truncate(body);
    if (status == 401 || status == 400) {
      return new EasyDocPermanentException(detail);
    }
    return new EasyDocException(detail);
  }

  public static String readBody(HttpEntity entity) throws IOException {
    if (entity == null) {
      return "";
    }
    return new String(EntityUtils.toByteArray(entity), StandardCharsets.UTF_8);
  }

  public static String readErrorBody(HttpEntity entity) throws IOException {
    if (entity == null) {
      return "";
    }
    byte[] bytes = EntityUtils.toByteArray(entity);
    int len = Math.min(bytes.length, 8 * 1024);
    return new String(bytes, 0, len, StandardCharsets.UTF_8);
  }

  public static String truncate(String body) {
    if (body == null) {
      return "";
    }
    return body.length() <= 200 ? body : body.substring(0, 200) + "...[truncated]";
  }
}
