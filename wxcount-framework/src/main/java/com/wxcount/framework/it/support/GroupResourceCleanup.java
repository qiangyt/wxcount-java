/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.it.support;

import com.wxcount.kailash.client.test.KailashSlot;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.core.env.Environment;

@Slf4j
public class GroupResourceCleanup implements DisposableBean {

  private static final List<String> SLOT_KEYS =
      List.of(
          "tangka.it.group.pg-slot",
          "tangka.it.group.redis-slot",
          "tangka.it.group.es-slot",
          "tangka.it.group.minio-slot-test",
          "tangka.it.group.minio-slot-other");

  private static final String PG_SLOT_KEY = "tangka.it.group.pg-slot";

  private static final Pattern SCHEMA_NAME = Pattern.compile("[A-Za-z0-9_]+");

  private final Environment env;

  public GroupResourceCleanup(Environment env) {
    this.env = env;
  }

  @Override
  public void destroy() {
    for (String key : SLOT_KEYS) {
      String slotId = env.getProperty(key);
      if (slotId == null) {
        continue;
      }

      try (KailashSlot slot = GroupBootstrap.takeSlot(slotId)) {
        if (slot == null) {

          log.warn(
              "[GroupResourceCleanup] slotId={} not found in SLOTS registry, skip return", slotId);
          continue;
        }
        if (PG_SLOT_KEY.equals(key)) {
          dropGroupSchemas(slot);
        }
        log.info("[GroupResourceCleanup] returned slot {}", slotId);
      } catch (Exception e) {
        log.error("[GroupResourceCleanup] return slot failed: {}", slotId, e);
      }
    }
  }

  @SuppressFBWarnings("SQL_NONCONSTANT_STRING_PASSED_TO_EXECUTE")
  private void dropGroupSchemas(KailashSlot slot) throws SQLException {
    List<String> schemas = new ArrayList<>();
    String shared = env.getProperty("tangka.it.group.schema.shared");
    if (shared != null) {
      schemas.add(shared);
    }
    String tenants = env.getProperty("tangka.it.group.tenants");
    if (tenants != null && !tenants.isBlank()) {
      for (String code : tenants.split(",")) {
        String schema = env.getProperty("tangka.it.group.schema." + code);
        if (schema != null) {
          schemas.add(schema);
        }
      }
    }
    if (schemas.isEmpty()) {
      return;
    }
    try (Connection conn =
            DriverManager.getConnection(
                slot.endpoint(), slot.credentials().username(), slot.credentials().password());
        Statement stmt = conn.createStatement()) {
      for (String schema : schemas) {
        if (!SCHEMA_NAME.matcher(schema).matches()) {

          log.warn(
              "[GroupResourceCleanup] schema name failed whitelist check, skip drop: {}", schema);
          continue;
        }
        stmt.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        log.info("[GroupResourceCleanup] dropped schema {}", schema);
      }
    }
  }
}
