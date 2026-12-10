/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.convert;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GotenbergHealthIndicator")
class GotenbergHealthIndicatorTest {

  private HttpServer server;

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.stop(0);
    }
  }

  private String startServerReturning(int statusCode) throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/health",
        exchange -> {
          byte[] body = "ok".getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(statusCode, body.length);
          try (OutputStream os = exchange.getResponseBody()) {
            os.write(body);
          }
        });
    server.start();
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  private static GotenbergHealthIndicator indicatorFor(String baseUrl) {
    ConvertProperties props = new ConvertProperties();
    props.setBaseUrl(baseUrl);
    return new GotenbergHealthIndicator(props);
  }

  @Test
  @DisplayName("Gotenberg returns 200 -> UP + details contain baseUrl")
  void up_whenGotenbergReturns200() throws IOException {
    String baseUrl = startServerReturning(200);

    Health health = indicatorFor(baseUrl).health();

    assertThat(health.getStatus()).isEqualTo(Status.UP);
    assertThat(health.getDetails()).containsEntry("baseUrl", baseUrl);
  }

  @Test
  @DisplayName("Gotenberg returns 503 -> DOWN + details use error key (probe name/value rewritten)")
  void down_whenGotenbergReturns503() throws IOException {
    String baseUrl = startServerReturning(503);

    Health health = indicatorFor(baseUrl).health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);

    assertThat(health.getDetails()).containsKey("error");
  }

  @Test
  @DisplayName("Gotenberg unreachable (connection refused) -> DOWN + error key")
  void down_whenConnectionRefused() {

    Health health = indicatorFor("http://127.0.0.1:1").health();

    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    assertThat(health.getDetails()).containsKey("error");
  }
}
