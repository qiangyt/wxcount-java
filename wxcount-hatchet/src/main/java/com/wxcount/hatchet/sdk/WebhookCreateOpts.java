/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk;

import java.util.Map;

public record WebhookCreateOpts(
    String name,
    String sourceName,
    String eventKeyExpression,
    String scopeExpression,
    Map<String, Object> staticPayload,
    Boolean returnEventAsResponsePayload,
    String authType,
    Map<String, Object> auth) {

  public static WebhookCreateOpts basic(
      String name, String sourceName, String eventKeyExpression, String username, String password) {
    return new WebhookCreateOpts(
        name,
        sourceName,
        eventKeyExpression,
        null,
        null,
        null,
        "BASIC",
        Map.of("username", username, "password", password));
  }

  public static WebhookCreateOpts apiKey(
      String name, String sourceName, String eventKeyExpression, String headerName, String apiKey) {
    return new WebhookCreateOpts(
        name,
        sourceName,
        eventKeyExpression,
        null,
        null,
        null,
        "API_KEY",
        Map.of("headerName", headerName, "apiKey", apiKey));
  }

  public static WebhookCreateOpts hmac(
      String name,
      String sourceName,
      String eventKeyExpression,
      String algorithm,
      String encoding,
      String signatureHeaderName,
      String signingSecret) {
    return new WebhookCreateOpts(
        name,
        sourceName,
        eventKeyExpression,
        null,
        null,
        null,
        "HMAC",
        Map.of(
            "algorithm",
            algorithm,
            "encoding",
            encoding,
            "signatureHeaderName",
            signatureHeaderName,
            "signingSecret",
            signingSecret));
  }
}
