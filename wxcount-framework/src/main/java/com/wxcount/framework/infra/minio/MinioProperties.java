package com.wxcount.framework.infra.minio;

import java.time.Duration;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.infra.minio")
public class MinioProperties {

  private String endpoint;

  private String accessKey;

  private String secretKey;

  private String bucket = "tk";

  private Duration healthTimeout = Duration.ofSeconds(5);
}
