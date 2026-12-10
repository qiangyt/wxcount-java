package com.wxcount.framework.event;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.event.broadcast")
public class EventBroadcastProperties {

  private boolean enabled = true;

  private boolean excludeSelf = true;
}
