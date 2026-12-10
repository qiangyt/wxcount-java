package com.wxcount.hatchet.sdk;

public record CelDebugResultDto(
    Boolean success, String value, String errorMessage, String evaluatedExpression) {}
