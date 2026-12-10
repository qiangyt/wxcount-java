/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.rest;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.BaseException;
import com.wxcount.common.exception.ClientException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import org.apache.hc.client5.http.classic.methods.HttpDelete;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPatch;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpPut;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import tools.jackson.core.type.TypeReference;

@SuppressWarnings({"PMD.CouplingBetweenObjects", "PMD.TooManyMethods", "PMD.VariableCanBeInlined"})
public final class HttpExchange {

  public static final int MAX_BODY_BYTES = 64 * 1024;

  private final CloseableHttpClient client;
  private final HttpMessageSerializer serializer;
  private final HeaderProvider headerProvider;
  private final RemoteErrorMapper errorMapper;

  private String baseUrl;

  public HttpExchange(
      CloseableHttpClient client,
      HttpMessageSerializer serializer,
      HeaderProvider headerProvider,
      RemoteErrorMapper errorMapper) {
    this(client, serializer, headerProvider, errorMapper, null);
  }

  public HttpExchange(
      CloseableHttpClient client,
      HttpMessageSerializer serializer,
      HeaderProvider headerProvider,
      RemoteErrorMapper errorMapper,
      String baseUrl) {
    this.client = client;
    this.serializer = serializer;
    this.headerProvider = headerProvider;
    this.errorMapper = errorMapper;
    this.baseUrl = baseUrl;
  }

  public void setBaseUrl(String baseUrl) {
    this.baseUrl = baseUrl;
  }

  public <T> T get(String url, Class<T> responseType) {
    return execute(new HttpGet(resolveUrl(url)), responseType);
  }

  public <T> T get(String url, TypeReference<T> responseType) {
    return execute(new HttpGet(resolveUrl(url)), responseType);
  }

  public byte[] getBytes(String url) {
    HttpGet req = new HttpGet(resolveUrl(url));
    applyHeaders(req);
    try {
      return client.execute(
          req,
          response -> {
            int status = response.getCode();
            HttpEntity entity = response.getEntity();
            if (status >= 400) {
              BaseException remoteError = errorMapper.map(status, readBody(entity), reqUri(req));
              throw remoteError;
            }
            return entity == null ? new byte[0] : EntityUtils.toByteArray(entity);
          });
    } catch (IOException e) {
      throw new ClientException(
          SystemErrorCode.CLIENT_IO_ERROR,
          "HTTP call failed: " + req.getMethod() + " " + reqUri(req),
          e);
    }
  }

  @SuppressWarnings("PMD.CloseResource")
  public InputStream getStream(String url) {
    HttpGet req = new HttpGet(resolveUrl(url));
    applyHeaders(req);
    try {
      CloseableHttpResponse response = client.execute(req);

      boolean handedOff = false;
      try {
        HttpEntity entity = response.getEntity();
        if (response.getCode() >= 400) {
          BaseException remoteError =
              errorMapper.map(response.getCode(), readBody(entity), reqUri(req));
          throw remoteError;
        }
        if (entity == null) {
          return InputStream.nullInputStream();
        }
        InputStream content = entity.getContent();
        handedOff = true;
        return new FilterInputStream(content) {
          @Override
          public void close() throws IOException {
            try {
              super.close();
            } finally {
              response.close();
            }
          }
        };
      } finally {
        if (!handedOff) {
          response.close();
        }
      }
    } catch (IOException e) {
      throw new ClientException(
          SystemErrorCode.CLIENT_IO_ERROR,
          "HTTP call failed: " + req.getMethod() + " " + reqUri(req),
          e);
    }
  }

  public <T> T post(String url, Object requestBody, Class<T> responseType) {
    return execute(withBody(new HttpPost(resolveUrl(url)), requestBody), responseType);
  }

  public <T> T post(String url, Object requestBody, TypeReference<T> responseType) {
    return execute(withBody(new HttpPost(resolveUrl(url)), requestBody), responseType);
  }

  public <T> T put(String url, Object requestBody, Class<T> responseType) {
    return execute(withBody(new HttpPut(resolveUrl(url)), requestBody), responseType);
  }

  public <T> T patch(String url, Object requestBody, Class<T> responseType) {
    return execute(withBody(new HttpPatch(resolveUrl(url)), requestBody), responseType);
  }

  public <T> T delete(String url, Class<T> responseType) {
    return execute(new HttpDelete(resolveUrl(url)), responseType);
  }

  String resolveUrl(String url) {
    if (url == null || url.isBlank()) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT, "HTTP request url must not be blank");
    }
    if (url.startsWith("http://") || url.startsWith("https://")) {
      return url;
    }
    if (baseUrl == null || baseUrl.isBlank()) {
      throw new BadRequestException(
          SystemErrorCode.INVALID_ARGUMENT,
          "HTTP relative url '" + url + "' requires non-blank baseUrl");
    }
    String base = baseUrl;
    String path = url;
    if (base.endsWith("/") && path.startsWith("/")) {
      path = path.substring(1);
    } else if (!base.endsWith("/") && !path.startsWith("/")) {
      base = base + "/";
    }
    return base + path;
  }

  private HttpUriRequestBase withBody(HttpUriRequestBase req, Object body) {
    String json = serializer.serialize(body);

    if (json == null) {
      json = "null";
    }
    req.setEntity(new StringEntity(json, ContentType.APPLICATION_JSON));
    return req;
  }

  private <T> T execute(HttpUriRequestBase req, Class<T> classType) {
    return doExecute(req, null, classType);
  }

  private <T> T execute(HttpUriRequestBase req, TypeReference<T> refType) {
    return doExecute(req, refType, null);
  }

  @SuppressWarnings("PMD.ExceptionAsFlowControl")
  private <T> T doExecute(HttpUriRequestBase req, TypeReference<T> refType, Class<T> classType) {
    applyHeaders(req);
    try {
      return client.execute(
          req,
          response -> {
            int status = response.getCode();
            HttpEntity entity = response.getEntity();
            String body = readBody(entity);
            if (status >= 400) {
              BaseException remoteError = errorMapper.map(status, body, reqUri(req));
              throw remoteError;
            }
            if (classType == Void.class || classType == void.class) {
              return null;
            }
            if (classType != null) {
              return serializer.deserialize(body, classType);
            }
            return serializer.deserialize(body, refType);
          });
    } catch (IOException e) {
      throw new ClientException(
          SystemErrorCode.CLIENT_IO_ERROR,
          "HTTP call failed: " + req.getMethod() + " " + reqUri(req),
          e);
    }
  }

  static String readBody(HttpEntity entity) throws IOException {
    if (entity == null) {
      return "";
    }
    byte[] bytes = EntityUtils.toByteArray(entity);
    int len = Math.min(bytes.length, MAX_BODY_BYTES);
    return new String(bytes, 0, len, StandardCharsets.UTF_8)
        + (bytes.length > MAX_BODY_BYTES ? "...[truncated]" : "");
  }

  private void applyHeaders(HttpUriRequestBase req) {
    headerProvider.headers().forEach(req::setHeader);
  }

  private static String reqUri(HttpUriRequestBase req) {
    try {
      return req.getUri().toString();
    } catch (URISyntaxException e) {
      return req.getRequestUri();
    }
  }
}
