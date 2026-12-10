/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.document.convert;

import com.wxcount.common.exception.BadGatewayException;
import com.wxcount.common.exception.BadRequestException;
import com.wxcount.framework.infra.InfraErrorCode;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

public class GotenbergFormatConverter implements FormatConverter {

  static final String CONVERT_PATH = "/forms/libreoffice/convert";

  private final RestClient restClient;

  public GotenbergFormatConverter(ConvertProperties properties) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();

    factory.setConnectTimeout(properties.getConnectTimeoutMs());
    factory.setReadTimeout(properties.getTimeoutMs());
    this.restClient =
        RestClient.builder().baseUrl(properties.getBaseUrl()).requestFactory(factory).build();
  }

  @Override
  public byte[] convertToPdf(byte[] source, String filename) {
    MultipartBodyBuilder bodyBuilder = new MultipartBodyBuilder();
    bodyBuilder
        .part(
            "files",
            new ByteArrayResource(source) {
              @Override
              public String getFilename() {
                return filename;
              }
            })
        .filename(filename);
    try {
      byte[] pdf =
          restClient
              .post()
              .uri(CONVERT_PATH)
              .contentType(MediaType.MULTIPART_FORM_DATA)
              .body(bodyBuilder.build())
              .retrieve()
              .onStatus(
                  status -> status.value() == 400,
                  (req, res) -> {
                    throw new BadRequestException(
                        InfraErrorCode.UNSUPPORTED_CONVERT_FORMAT, new Object[] {filename});
                  })
              .body(byte[].class);
      if (pdf == null) {
        throw new BadGatewayException(
            InfraErrorCode.CONVERT_FAILED, new Object[] {"empty response body"});
      }
      return pdf;
    } catch (ResourceAccessException e) {

      throw new BadGatewayException(
          InfraErrorCode.CONVERT_FAILED, "Gotenberg unreachable: " + e.getMessage(), e);
    } catch (RestClientResponseException e) {

      throw new BadGatewayException(
          InfraErrorCode.CONVERT_FAILED,
          "Gotenberg returned status " + e.getStatusCode().value(),
          e);
    }
  }
}
