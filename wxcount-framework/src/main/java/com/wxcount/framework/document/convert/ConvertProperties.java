package com.wxcount.framework.document.convert;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.framework.convert")
public class ConvertProperties {

  private String baseUrl;

  private int timeoutMs = 60_000;

  private int connectTimeoutMs = 5_000;
}
