package com.wxcount.common.document.easydoc;

import tools.jackson.databind.JsonNode;

public record EasyDocPollResult(String status, JsonNode results) {}
