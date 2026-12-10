/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.it.support;

import com.wxcount.kailash.client.test.KailashSlot;
import com.wxcount.kailash.client.test.KailashSlotExtension;
import com.wxcount.kailash.plugin.pg.PgSeedSpec;
import com.wxcount.kailash.plugin.pg.PgSlotSpec;
import com.wxcount.kailash.plugin.redis.KailashRedisSupport;
import com.wxcount.kailash.plugin.redis.RedisSeedSpec;
import com.wxcount.kailash.plugin.redis.RedisSlotSpec;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.springframework.test.context.DynamicPropertyRegistry;

@Slf4j
public final class GroupBootstrap {

  public static final String KAILASH_BASE_URL = "http://localhost:18080";

  private static final String CALLER_APP = "wxcount-it";

  private static final String CALLER_RUN =
      "run-" + System.currentTimeMillis() + "-" + ProcessHandle.current().pid();

  public static PgSlotSpec pgSpec(String schemaSuffix, Boolean createSchemaPrivilege) {
    PgSlotSpec spec =
        new PgSlotSpec(schemaSuffix, new PgSeedSpec(List.of()), createSchemaPrivilege);
    spec.setCallerApp(CALLER_APP);
    spec.setCallerRun(CALLER_RUN);
    spec.setTimeoutSeconds(900);
    return spec;
  }

  public static RedisSlotSpec redisSpec() {
    RedisSlotSpec spec = new RedisSlotSpec(new RedisSeedSpec(List.of()));
    spec.setCallerApp(CALLER_APP);
    spec.setCallerRun(CALLER_RUN);
    spec.setTimeoutSeconds(900);
    return spec;
  }

  public static final String KAILASH_AUTH_USER =
      System.getenv().getOrDefault("KAILASH_E2E_USER", "e2e-runner");

  public static final String KAILASH_AUTH_PASSWORD = requireE2ePassword();

  private static String requireE2ePassword() {
    return requireE2ePassword(System.getenv("KAILASH_E2E_PASSWORD"));
  }

  static String requireE2ePassword(String password) {
    if (password == null || password.isBlank()) {
      throw new IllegalStateException(
          "KAILASH_E2E_PASSWORD is not set (Kailash acquire requires auth since 2026-09-02). "
              + "Fix: export KAILASH_E2E_PASSWORD=<value from kailash/deploy/.env>, or run via the "
              + "repo build.py, which injects it from kailash/deploy/.env automatically.");
    }
    return password;
  }

  private static final Map<String, KailashSlot> SLOTS = new ConcurrentHashMap<>();

  private GroupBootstrap() {}

  public static String bootstrap(DynamicPropertyRegistry registry, GroupSpec spec) {
    return bootstrap(registry, spec, "tenant-");
  }

  @SuppressWarnings({"PMD.CloseResource", "PMD.UseConcurrentHashMap"})
  public static String bootstrap(
      DynamicPropertyRegistry registry, GroupSpec spec, String tenantBucketPrefix) {
    if (tenantBucketPrefix == null || tenantBucketPrefix.isBlank()) {
      throw new IllegalArgumentException(
          "tenantBucketPrefix must not be empty (default: \"tenant-\")");
    }
    String suffix =
        System.nanoTime() % 100_000 + "_" + Integer.toHexString(System.identityHashCode(spec));
    String sharedSchema = "shared_it_" + spec.groupName() + "_" + suffix;
    Map<String, String> tenantSchemas = new LinkedHashMap<>();
    for (String code : spec.tenantCodes()) {
      tenantSchemas.put(code, "tenant_" + code + "_" + suffix);
    }

    log.info(
        "[GroupBootstrap] group={} sharedSchema={} tenants={}",
        spec.groupName(),
        sharedSchema,
        tenantSchemas.keySet());

    KailashSlotExtension pgSlot =
        KailashSlotExtension.forSpec(
            KAILASH_BASE_URL,
            pgSpec(spec.groupName() + "_it_" + suffix, true),
            false,
            KAILASH_AUTH_USER,
            KAILASH_AUTH_PASSWORD);
    pgSlot.acquireNow();

    KailashSlot pg = pgSlot.slot();
    String pgSlotId = pg.slot().slotId();
    SLOTS.put(pgSlotId, pg);

    flywayAndSeed(pgSlot, spec, sharedSchema, tenantSchemas, tenantBucketPrefix);

    String redisSlotId = null;
    KailashSlotExtension redisSlot = null;
    if (spec.redis()) {
      redisSlot =
          KailashSlotExtension.forSpec(
              KAILASH_BASE_URL, redisSpec(), false, KAILASH_AUTH_USER, KAILASH_AUTH_PASSWORD);
      redisSlot.acquireNow();
      KailashSlot redis = redisSlot.slot();
      redisSlotId = redis.slot().slotId();
      SLOTS.put(redisSlotId, redis);
    }

    registerProperties(
        registry,
        spec,
        pgSlot,
        redisSlot,
        pgSlotId,
        redisSlotId,
        sharedSchema,
        tenantSchemas,
        tenantBucketPrefix);
    log.info("[GroupBootstrap] group={} bootstrap completed", spec.groupName());
    return suffix;
  }

  public static KailashSlot takeSlot(String slotId) {
    return SLOTS.remove(slotId);
  }

  public static void registerSlot(String slotId, KailashSlot slot) {
    SLOTS.put(slotId, slot);
  }

  @SuppressFBWarnings("REC_CATCH_EXCEPTION")
  private static void flywayAndSeed(
      KailashSlotExtension pgSlot,
      GroupSpec spec,
      String sharedSchema,
      Map<String, String> tenantSchemas,
      String tenantBucketPrefix) {
    HikariConfig config = new HikariConfig();
    config.setPoolName("group-bootstrap-" + spec.groupName());
    config.setJdbcUrl(pgSlot.endpoint());
    config.setUsername(pgSlot.credentials().username());
    config.setPassword(pgSlot.credentials().password());
    config.setMaximumPoolSize(4);
    config.setConnectionInitSql("SET search_path TO " + sharedSchema + ", public");
    try (HikariDataSource ds = new HikariDataSource(config)) {
      flyway(ds, "classpath:db/migration/shared", sharedSchema);
      insertTenants(ds, sharedSchema, tenantSchemas, tenantBucketPrefix);
      for (Map.Entry<String, String> e : tenantSchemas.entrySet()) {
        flyway(ds, "classpath:db/migration/tenant", e.getValue());
      }
      if (spec.seedHook() != null) {
        spec.seedHook().seed(ds, tenantSchemas, sharedSchema);
      }
    } catch (Exception e) {
      throw new IllegalStateException(
          "[GroupBootstrap] bootstrap failed, group=" + spec.groupName(), e);
    }
  }

  private static void flyway(DataSource ds, String location, String schema) {
    Flyway.configure()
        .dataSource(ds)
        .locations(location)
        .defaultSchema(schema)
        .placeholders(Map.of("schema", schema))
        .baselineOnMigrate(true)
        .load()
        .migrate();
  }

  @SuppressFBWarnings("SQL_PREPARED_STATEMENT_GENERATED_FROM_NONCONSTANT_STRING")
  private static void insertTenants(
      DataSource ds,
      String sharedSchema,
      Map<String, String> tenantSchemas,
      String tenantBucketPrefix)
      throws java.sql.SQLException {
    for (Map.Entry<String, String> e : tenantSchemas.entrySet()) {
      try (java.sql.Connection c = ds.getConnection();
          java.sql.PreparedStatement ps =
              c.prepareStatement(
                  "INSERT INTO "
                      + sharedSchema
                      + ".plt_tenant(code,name,status,db_schema,es_index_prefix,minio_bucket,redis_prefix,hatchet_tenant_key)"
                      + " VALUES(?,?,?,?,?,?,?,?)")) {
        ps.setString(1, e.getKey());
        ps.setString(2, e.getKey());
        ps.setString(3, "active");
        ps.setString(4, e.getValue());
        ps.setString(5, e.getValue());
        ps.setString(6, tenantBucketPrefix + e.getKey().replace('_', '-'));
        ps.setString(7, "t:" + e.getKey() + ":");
        ps.setString(8, e.getValue());
        ps.executeUpdate();
      }
    }
  }

  private static void registerProperties(
      DynamicPropertyRegistry registry,
      GroupSpec spec,
      KailashSlotExtension pgSlot,
      KailashSlotExtension redisSlot,
      String pgSlotId,
      String redisSlotId,
      String sharedSchema,
      Map<String, String> tenantSchemas,
      String tenantBucketPrefix) {

    registry.add("wxcount.datasource.shared.url", pgSlot::endpoint);
    registry.add("wxcount.datasource.shared.username", () -> pgSlot.credentials().username());
    registry.add("wxcount.datasource.shared.password", () -> pgSlot.credentials().password());
    registry.add("wxcount.datasource.shared.driver-class-name", () -> "org.postgresql.Driver");
    registry.add("wxcount.datasource.shared.schema", () -> sharedSchema);
    registry.add("wxcount.datasource.shared.skip-migration", () -> "true");

    registry.add("wxcount.it.group.pg-slot", () -> pgSlotId);
    registry.add("wxcount.it.group.schema.shared", () -> sharedSchema);

    registry.add("wxcount.broadcast.global-channel-prefix", () -> sharedSchema);

    registry.add("wxcount.infra.minio.tenant-bucket-prefix", () -> tenantBucketPrefix);
    for (Map.Entry<String, String> e : tenantSchemas.entrySet()) {
      registry.add("wxcount.it.group.schema." + e.getKey(), e::getValue);
    }

    registry.add("wxcount.it.group.tenants", () -> String.join(",", spec.tenantCodes()));

    if (!spec.tenantCodes().isEmpty()) {
      registry.add("wxcount.it.group.default-tenant", () -> spec.tenantCodes().get(0));
    }
    if (redisSlot != null) {
      registry.add("wxcount.it.group.redis-slot", () -> redisSlotId);
      registry.add("spring.data.redis.host", () -> extractHost(redisSlot.endpoint()));
      registry.add("spring.data.redis.port", () -> extractPort(redisSlot.endpoint()));

      if (redisSlot.credentials() != null && redisSlot.credentials().password() != null) {
        registry.add("spring.data.redis.password", () -> redisSlot.credentials().password());
      }
      Integer dbIndex = KailashRedisSupport.parseDatabase(redisSlot.slot().resourceName());
      if (dbIndex != null) {

        registry.add("spring.data.redis.database", () -> dbIndex);
      }
    }
  }

  static String extractHost(String endpoint) {
    if (endpoint == null) {
      return "localhost";
    }
    int slash = endpoint.indexOf("//");
    if (slash < 0) {
      return "localhost";
    }
    String afterScheme = endpoint.substring(slash + 2);
    int colon = afterScheme.indexOf(':');
    return colon > 0 ? afterScheme.substring(0, colon) : afterScheme;
  }

  static String extractPort(String endpoint) {
    if (endpoint == null) {
      return "6379";
    }
    int slash = endpoint.indexOf("//");
    if (slash < 0) {
      return "6379";
    }
    String afterScheme = endpoint.substring(slash + 2);
    int colon = afterScheme.indexOf(':');
    return colon > 0 ? afterScheme.substring(colon + 1) : "6379";
  }
}
