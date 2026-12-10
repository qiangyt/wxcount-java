/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.tenant;

import java.util.Set;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "wxcount.tenant")
public class TenantProperties {

  private Routing routing = new Routing();

  private Resolver resolver = new Resolver();

  @Data
  public static class Routing {
    private boolean enabled = true;
  }

  @Data
  public static class Resolver {
    private Filter filter = new Filter();

    @Data
    public static class Filter {

      private Set<String> excludedPrefixes = Set.of();
    }
  }
}
