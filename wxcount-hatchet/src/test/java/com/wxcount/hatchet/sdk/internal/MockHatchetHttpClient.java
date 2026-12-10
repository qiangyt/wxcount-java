/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.http.message.BasicClassicHttpResponse;
import org.apache.hc.core5.http.protocol.HttpContext;

public final class MockHatchetHttpClient extends CloseableHttpClient {

  private CloseableHttpResponse response;
  private IOException error;
  ClassicHttpRequest lastRequest;

  public void setResponse(int status, String body) {
    BasicClassicHttpResponse basic = new BasicClassicHttpResponse(status);
    basic.setEntity(new StringEntity(body, StandardCharsets.UTF_8));
    this.response = CloseableHttpResponse.adapt(basic);
  }

  public void setError(IOException error) {
    this.error = error;
  }

  public ClassicHttpRequest getLastRequest() {
    return lastRequest;
  }

  @Override
  protected CloseableHttpResponse doExecute(
      HttpHost target, ClassicHttpRequest request, HttpContext context) throws IOException {
    this.lastRequest = request;
    if (error != null) {
      throw error;
    }
    return response;
  }

  @Override
  public void close() throws IOException {

  }

  @Override
  public void close(org.apache.hc.core5.io.CloseMode closeMode) {

  }
}
