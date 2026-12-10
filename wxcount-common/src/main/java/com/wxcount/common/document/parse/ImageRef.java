package com.wxcount.common.document.parse;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ImageRef(@JsonProperty("format") String format, @JsonProperty("url") String url) {}
