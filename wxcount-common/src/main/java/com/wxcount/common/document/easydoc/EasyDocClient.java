package com.wxcount.common.document.easydoc;

import com.wxcount.common.json.JacksonHelper;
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
public class EasyDocClient {

  static final String SUBMIT_PATH = "/v1/easydoc/parse";

  static final String POLL_PATH_PREFIX = "/v1/easydoc/parse/";

  private final CloseableHttpClient httpClient;
  private final EasyDocProperties props;

  public EasyDocClient(CloseableHttpClient httpClient, EasyDocProperties props) {
    this.httpClient = httpClient;
    this.props = props;
  }

  public String submit(byte[] fileBytes, String fileName, String mode) {
    long startNanos = System.nanoTime();
    HttpPost request = new HttpPost(props.getBaseUrl() + SUBMIT_PATH);
    request.setHeader("api-key", props.getApiKey());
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
          elapsedMillis(startNanos),
          taskId);
      return taskId;
    } catch (EasyDocException e) {

      log.warn(
          "[easydoc] submit 失败 file={}, mode={}, permanent={}, took={}ms, reason={}",
          fileName,
          mode,
          e.isPermanent(),
          elapsedMillis(startNanos),
          e.getMessage());
      throw e;
    } catch (IOException e) {
      log.warn(
          "[easydoc] submit 网络失败 file={}, mode={}, took={}ms, reason={}",
          fileName,
          mode,
          elapsedMillis(startNanos),
          e.getMessage());
      throw new EasyDocException("EasyDoc submit 网络失败: " + e.getMessage(), e);
    }
  }

  public EasyDocPollResult poll(String taskId) {
    long startNanos = System.nanoTime();
    HttpGet request = new HttpGet(props.getBaseUrl() + POLL_PATH_PREFIX + taskId);
    request.setHeader("api-key", props.getApiKey());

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
          elapsedMillis(startNanos),
          result.status());
      return result;
    } catch (EasyDocException e) {
      log.warn(
          "[easydoc] poll 失败 taskId={}, permanent={}, took={}ms, reason={}",
          taskId,
          e.isPermanent(),
          elapsedMillis(startNanos),
          e.getMessage());
      throw e;
    } catch (IOException e) {
      log.warn(
          "[easydoc] poll 网络失败 taskId={}, took={}ms, reason={}",
          taskId,
          elapsedMillis(startNanos),
          e.getMessage());
      throw new EasyDocException("EasyDoc poll 网络失败: " + e.getMessage(), e);
    }
  }

  private static EasyDocException classifyHttpError(String op, int status, String body) {
    String detail = "EasyDoc " + op + " HTTP " + status + ": " + truncate(body);
    if (status == 401 || status == 400) {
      return new EasyDocPermanentException(detail);
    }
    return new EasyDocException(detail);
  }

  private static String readBody(HttpEntity entity) throws IOException {
    if (entity == null) {
      return "";
    }
    return new String(EntityUtils.toByteArray(entity), StandardCharsets.UTF_8);
  }

  private static String readErrorBody(HttpEntity entity) throws IOException {
    if (entity == null) {
      return "";
    }
    byte[] bytes = EntityUtils.toByteArray(entity);
    int len = Math.min(bytes.length, 8 * 1024);
    return new String(bytes, 0, len, StandardCharsets.UTF_8);
  }

  private static String truncate(String body) {
    if (body == null) {
      return "";
    }
    return body.length() <= 200 ? body : body.substring(0, 200) + "...[truncated]";
  }

  private static long elapsedMillis(long startNanos) {
    return (System.nanoTime() - startNanos) / 1_000_000;
  }

  public record EasyDocPollResult(String status, JsonNode results) {}
}
