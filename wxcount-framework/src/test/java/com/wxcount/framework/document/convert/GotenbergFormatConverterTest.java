/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.convert;

import com.sun.net.httpserver.HttpServer;
import com.wxcount.common.exception.BadGatewayException;
import com.wxcount.common.exception.BadRequestException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GotenbergFormatConverterTest {

  private HttpServer server;
  private GotenbergFormatConverter converter;

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.stop(0);
    }
  }

  private void startStub(int status, byte[] body) throws IOException {
    server = HttpServer.create(new InetSocketAddress(0), 0);
    server.createContext(
        "/forms/libreoffice/convert",
        exchange -> {
          exchange.sendResponseHeaders(status, body.length);
          try (OutputStream os = exchange.getResponseBody()) {
            os.write(body);
          }
        });
    server.start();
    ConvertProperties props = new ConvertProperties();
    props.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
    props.setTimeoutMs(5000);
    converter = new GotenbergFormatConverter(props);
  }

  @Test
  @DisplayName("200 → returns PDF bytes")
  void convertSuccess() throws Exception {
    startStub(200, "%PDF-1.7 fake".getBytes(StandardCharsets.UTF_8));
    byte[] pdf =
        converter.convertToPdf("word bytes".getBytes(StandardCharsets.UTF_8), "contract.docx");
    assertArrayEquals("%PDF-1.7 fake".getBytes(StandardCharsets.UTF_8), pdf);
  }

  @Test
  @DisplayName("400 → BadRequestException(INFRA-4002 unsupported format)")
  void unsupportedFormat() throws Exception {
    startStub(400, "unsupported".getBytes(StandardCharsets.UTF_8));
    BadRequestException e =
        assertThrows(BadRequestException.class, () -> converter.convertToPdf(new byte[1], "x.exe"));
    assertEquals("INFRA-4002", e.getErrorCode().code());
  }

  @Test
  @DisplayName("502/upstream failure → BadGatewayException(INFRA-5003)")
  void upstreamFailure() throws Exception {
    startStub(502, "bad gateway".getBytes(StandardCharsets.UTF_8));
    BadGatewayException e =
        assertThrows(
            BadGatewayException.class, () -> converter.convertToPdf(new byte[1], "a.docx"));
    assertEquals("INFRA-5003", e.getErrorCode().code());
  }
}
