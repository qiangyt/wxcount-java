package com.wxcount.framework.hatchet.sdk;

public record CelDebugResultDto(
    Boolean success, String value, String errorMessage, String evaluatedExpression) {}
