/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import io.grpc.ManagedChannel;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.BiConsumer;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class HatchetTenantChannelFactory {

  private final ConcurrentMap<String, ManagedChannel> channels = new ConcurrentHashMap<>();
  private final BiConsumer<String, ManagedChannel> onCreate;
  private final String host;
  private final int port;

  public HatchetTenantChannelFactory() {
    this((tenantCode, channel) -> {}, "localhost", 7077);
  }

  public HatchetTenantChannelFactory(BiConsumer<String, ManagedChannel> onCreate) {
    this(onCreate, "localhost", 7077);
  }

  public HatchetTenantChannelFactory(
      BiConsumer<String, ManagedChannel> onCreate, String host, int port) {
    this.onCreate = onCreate;
    this.host = host;
    this.port = port;
  }

  public ManagedChannel getChannel(String tenantCode, String token) {

    validateTenantCode(tenantCode);
    validateToken(token);

    return channels.computeIfAbsent(
        tenantCode,
        code -> {
          ManagedChannel channel = buildChannel(code, token);
          onCreate.accept(code, channel);
          log.info("[hatchet-channel] created channel for tenant={}", code);
          return channel;
        });
  }

  public void evict(String tenantCode) {
    ManagedChannel removed = channels.remove(tenantCode);
    if (removed != null && !removed.isShutdown()) {
      removed.shutdown();
      log.info("[hatchet-channel] evicted and closed channel for tenant={}", tenantCode);
    } else if (removed == null && log.isDebugEnabled()) {
      log.debug("[hatchet-channel] evict skipped: tenant={} not in cache", tenantCode);
    }
  }

  @PreDestroy
  public void close() {
    if (channels.isEmpty()) {
      if (log.isDebugEnabled()) {
        log.debug("[hatchet-channel] no channels to close");
      }
      return;
    }

    log.info("[hatchet-channel] closing all channels, count={}", channels.size());
    channels.forEach(
        (tenantCode, channel) -> {
          if (!channel.isShutdown()) {
            channel.shutdown();
            if (log.isDebugEnabled()) {
              log.debug("[hatchet-channel] closed channel for tenant={}", tenantCode);
            }
          }
        });
    channels.clear();
  }

  private static void validateTenantCode(String tenantCode) {
    if (tenantCode == null || tenantCode.isBlank()) {
      throw new HatchetArgumentException("tenantCode must not be null or blank");
    }
  }

  private static void validateToken(String token) {
    if (token == null || token.isBlank()) {
      throw new HatchetArgumentException("token must not be null or blank");
    }
  }

  private ManagedChannel buildChannel(String tenantCode, String token) {
    if (log.isDebugEnabled()) {
      log.debug("[hatchet-channel] building channel for tenant={}", tenantCode);
    }

    return HatchetChannelManager.buildManagedChannel(host, port, token, false);
  }
}
