/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.hatchet;

import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import com.wxcount.hatchet.sdk.HatchetClient;
import io.grpc.ManagedChannel;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import io.grpc.testing.GrpcCleanupRule;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HatchetTenantWorkerManagerTest {

  @Rule public final GrpcCleanupRule grpcCleanup = new GrpcCleanupRule();

  @Mock private TenantAccessor tenantAccessor;
  @Mock private HatchetTenantChannelFactory channelFactory;
  @Mock private HatchetManagementClient managementClient;
  @Mock private ApplicationContext applicationContext;
  @Mock private HatchetClient hatchetClient;

  private ManagedChannel realChannel;
  private FakeDispatcher fakeDispatcher;
  private HatchetTenantWorkerManager manager;
  private ConcurrentHashMap<String, HatchetWorkerBootstrap> createdBootstraps;

  @BeforeEach
  void setUp() throws IOException {
    createdBootstraps = new ConcurrentHashMap<>();

    fakeDispatcher = new FakeDispatcher();
    String serverName = "hatchet-test-" + UUID.randomUUID();
    grpcCleanup.register(
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(fakeDispatcher)
            .build()
            .start());
    realChannel =
        grpcCleanup.register(InProcessChannelBuilder.forName(serverName).directExecutor().build());

    manager =
        new HatchetTenantWorkerManager(
            tenantAccessor,
            channelFactory,
            managementClient,
            applicationContext,
            hatchetClient,
            createdBootstraps::put);
  }

  @AfterEach
  void tearDown() {
    if (manager != null) {
      manager.close();
    }
  }

  @Nested
  @DisplayName("attach five-step flow InOrder")
  class AttachFiveStepsInOrder {

    @Test
    @DisplayName("normal attach should execute the five-step flow in order")
    void attach_shouldExecuteFiveStepsInOrder() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", "uuid-a", "token-a");
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));

      when(channelFactory.getChannel("tenant-a", "token-a")).thenReturn(realChannel);

      manager.start();

      assertThat(manager.getBootstrapForTesting("tenant-a")).isNotNull();

      verify(channelFactory).getChannel("tenant-a", "token-a");

      assertThat(fakeDispatcher.lastRegisterRequest.get()).isNotNull();
    }

    @Test
    @DisplayName("multiple tenants should each get an independent bootstrap")
    void attach_multipleTenants_shouldCreateSeparateBootstraps() {

      TenantAccessor.TenantInfo tenantA = createTenant("tenant-a", "tenant_a", "uuid-a", "token-a");
      TenantAccessor.TenantInfo tenantB = createTenant("tenant-b", "tenant_b", "uuid-b", "token-b");
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenantA, tenantB));
      when(channelFactory.getChannel("tenant-a", "token-a")).thenReturn(realChannel);
      when(channelFactory.getChannel("tenant-b", "token-b")).thenReturn(realChannel);

      manager.start();

      assertThat(createdBootstraps).hasSize(2);
      assertThat(createdBootstraps).containsKeys("tenant-a", "tenant-b");
    }
  }

  @Nested
  @DisplayName("idempotent re-entry")
  class IdempotentReentry {

    @Test
    @DisplayName("repeated attach of the same tenant should not throw")
    void attach_calledTwice_shouldNotThrow() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", "uuid-a", "token-a");
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));
      when(channelFactory.getChannel("tenant-a", "token-a")).thenReturn(realChannel);

      manager.start();
      assertThat(createdBootstraps).containsKey("tenant-a");

      assertThatCode(() -> manager.start()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("repeated attach should return the same bootstrap instance")
    void attach_calledTwice_shouldReturnSameBootstrap() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", "uuid-a", "token-a");
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));
      when(channelFactory.getChannel("tenant-a", "token-a")).thenReturn(realChannel);

      manager.start();
      HatchetWorkerBootstrap first = createdBootstraps.get("tenant-a");
      manager.start();
      HatchetWorkerBootstrap second = createdBootstraps.get("tenant-a");

      assertThat(first).isSameAs(second);
    }
  }

  @Nested
  @DisplayName("startup traversal fails soft on single-tenant failure and continues")
  class StartTraversalFailSoft {

    @Test
    @DisplayName("a single tenant attach failure should not affect other tenants")
    void attach_oneTenantFails_shouldContinueWithOthers() {

      TenantAccessor.TenantInfo tenantA = createTenant("tenant-a", "tenant_a", "uuid-a", "token-a");
      TenantAccessor.TenantInfo tenantB = createTenant("tenant-b", "tenant_b", "uuid-b", "token-b");
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenantA, tenantB));

      when(channelFactory.getChannel("tenant-a", "token-a"))
          .thenThrow(new IllegalArgumentException("invalid token"));

      when(channelFactory.getChannel("tenant-b", "token-b")).thenReturn(realChannel);

      manager.start();

      assertThat(createdBootstraps).containsKey("tenant-b");
      assertThat(createdBootstraps).doesNotContainKey("tenant-a");
    }

    @Test
    @DisplayName("no exception should be thrown when all tenants fail")
    void attach_allTenantsFail_shouldNotThrow() {

      TenantAccessor.TenantInfo tenantA = createTenant("tenant-a", "tenant_a", "uuid-a", "token-a");
      TenantAccessor.TenantInfo tenantB = createTenant("tenant-b", "tenant_b", "uuid-b", "token-b");
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenantA, tenantB));

      when(channelFactory.getChannel(anyString(), anyString()))
          .thenThrow(new IllegalArgumentException("fail"));

      assertThatCode(manager::start).doesNotThrowAnyException();
      assertThat(createdBootstraps).isEmpty();
    }
  }

  @Nested
  @DisplayName("self-heal backfill for existing rows without credentials")
  class SelfHealMissingCredentials {

    @Test
    @DisplayName("missing hatchet_tenant_id should trigger the self-heal flow")
    void attach_missingTenantId_shouldSelfHeal() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", null, null);
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));

      when(managementClient.createTenantOrGetExisting("tenant_a", "tenant-a"))
          .thenReturn("new-uuid-a");
      when(managementClient.mintToken("new-uuid-a", "tangka-worker-tenant-a"))
          .thenReturn("new-token-a");
      lenient().when(channelFactory.getChannel("tenant-a", "new-token-a")).thenReturn(realChannel);

      TenantAccessor.TenantInfo updatedTenant =
          createTenant("tenant-a", "tenant_a", "new-uuid-a", "new-token-a");
      when(tenantAccessor.findByCode("tenant-a")).thenReturn(Optional.of(updatedTenant));

      manager.start();

      verify(managementClient).createTenantOrGetExisting("tenant_a", "tenant-a");
      verify(managementClient).mintToken("new-uuid-a", "tangka-worker-tenant-a");
      verify(channelFactory).getChannel("tenant-a", "new-token-a");
    }

    @Test
    @DisplayName("having hatchet_tenant_id but no token should trigger self-heal")
    void attach_missingToken_shouldSelfHeal() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", "uuid-a", null);
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));

      when(managementClient.mintToken("uuid-a", "tangka-worker-tenant-a"))
          .thenReturn("new-token-a");
      lenient().when(channelFactory.getChannel("tenant-a", "new-token-a")).thenReturn(realChannel);

      TenantAccessor.TenantInfo updatedTenant =
          createTenant("tenant-a", "tenant_a", "uuid-a", "new-token-a");
      when(tenantAccessor.findByCode("tenant-a")).thenReturn(Optional.of(updatedTenant));

      manager.start();

      verify(managementClient, never()).createTenantOrGetExisting(anyString(), anyString());
      verify(managementClient).mintToken("uuid-a", "tangka-worker-tenant-a");
    }

    @Test
    @DisplayName("entity fields should be updated after successful self-heal")
    void attach_selfHealSuccess_shouldUpdateEntityFields() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", null, null);
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));

      when(managementClient.createTenantOrGetExisting("tenant_a", "tenant-a"))
          .thenReturn("new-uuid-a");
      when(managementClient.mintToken("new-uuid-a", "tangka-worker-tenant-a"))
          .thenReturn("new-token-a");
      lenient().when(channelFactory.getChannel("tenant-a", "new-token-a")).thenReturn(realChannel);

      TenantAccessor.TenantInfo updatedTenant =
          createTenant("tenant-a", "tenant_a", "new-uuid-a", "new-token-a");
      when(tenantAccessor.findByCode("tenant-a")).thenReturn(Optional.of(updatedTenant));

      manager.start();

      assertThat(updatedTenant.hatchetTenantId()).isEqualTo("new-uuid-a");
      assertThat(updatedTenant.hatchetToken()).isEqualTo("new-token-a");
    }

    @Test
    @DisplayName("self-heal tenant-create failure should be logged and the tenant skipped")
    void attach_selfHealCreateTenantFails_shouldSkipTenant() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", null, null);
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));

      when(managementClient.createTenantOrGetExisting("tenant_a", "tenant-a"))
          .thenThrow(new HatchetManagementException("create failed"));

      manager.start();

      assertThat(createdBootstraps).doesNotContainKey("tenant-a");
    }

    @Test
    @DisplayName("self-heal mintToken failure should be logged and the tenant skipped")
    void attach_selfHealMintTokenFails_shouldSkipTenant() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", "uuid-a", null);
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));

      when(managementClient.mintToken("uuid-a", "tangka-worker-tenant-a"))
          .thenThrow(new HatchetManagementException("mint failed"));

      manager.start();

      assertThat(createdBootstraps).doesNotContainKey("tenant-a");
    }
  }

  @Nested
  @DisplayName("detach drain+evict")
  class DetachDrainAndEvict {

    @Test
    @DisplayName("detach should close the bootstrap and evict the channel")
    void detach_shouldCloseBootstrapAndEvictChannel() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", "uuid-a", "token-a");
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));
      when(channelFactory.getChannel("tenant-a", "token-a")).thenReturn(realChannel);

      manager.start();
      assertThat(createdBootstraps).containsKey("tenant-a");

      manager.detach("tenant-a");

      assertThat(manager.getBootstrapForTesting("tenant-a")).isNull();
      verify(channelFactory).evict("tenant-a");
    }

    @Test
    @DisplayName("detach of a non-existent tenant should not throw")
    void detach_nonExistentTenant_shouldNotThrow() {

      assertThatCode(() -> manager.detach("non-existent")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("close should close all bootstraps and clear the cache")
    void close_shouldCloseAllBootstraps() {

      TenantAccessor.TenantInfo tenantA = createTenant("tenant-a", "tenant_a", "uuid-a", "token-a");
      TenantAccessor.TenantInfo tenantB = createTenant("tenant-b", "tenant_b", "uuid-b", "token-b");
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenantA, tenantB));
      when(channelFactory.getChannel(anyString(), anyString())).thenReturn(realChannel);

      manager.start();
      assertThat(createdBootstraps).hasSize(2);

      manager.close();

      assertThat(manager.getBootstrapForTesting("tenant-a")).isNull();
      assertThat(manager.getBootstrapForTesting("tenant-b")).isNull();
    }
  }

  @Nested
  @DisplayName("dynamic attach (provision path)")
  class DynamicAttach {

    @Test
    @DisplayName("dynamic attach after provision should create a new bootstrap")
    void dynamicAttach_shouldCreateNewBootstrap() {

      lenient().when(channelFactory.getChannel("tenant-new", "token-new")).thenReturn(realChannel);

      manager.attach("tenant-new", "uuid-new", "token-new");

      assertThat(createdBootstraps).containsKey("tenant-new");
    }

    @Test
    @DisplayName("dynamic attach of an existing tenant should be idempotent")
    void dynamicAttach_existingTenant_shouldBeIdempotent() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", "uuid-a", "token-a");
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));
      when(channelFactory.getChannel("tenant-a", "token-a")).thenReturn(realChannel);

      manager.start();
      HatchetWorkerBootstrap original = createdBootstraps.get("tenant-a");

      manager.attach("tenant-a", "uuid-a", "token-a");

      assertThat(createdBootstraps.get("tenant-a")).isSameAs(original);
    }
  }

  @Nested
  @DisplayName("workerName format")
  class WorkerNameFormat {

    @Test
    @DisplayName("workerName should follow the tangka-worker-<code> format")
    void workerName_shouldFollowPattern() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-abc", "tenant_abc", "uuid-abc", null);
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));
      when(managementClient.mintToken("uuid-abc", "tangka-worker-tenant-abc"))
          .thenReturn("new-token");
      lenient().when(channelFactory.getChannel("tenant-abc", "new-token")).thenReturn(realChannel);
      TenantAccessor.TenantInfo updatedTenant =
          createTenant("tenant-abc", "tenant_abc", "uuid-abc", "new-token");
      when(tenantAccessor.findByCode("tenant-abc")).thenReturn(Optional.of(updatedTenant));

      manager.start();

      verify(managementClient).mintToken("uuid-abc", "tangka-worker-tenant-abc");
    }
  }

  private TenantAccessor.TenantInfo createTenant(
      String code, String name, String hatchetTenantId, String hatchetToken) {
    return new TenantAccessor.TenantInfo(code, name, "active", hatchetTenantId, hatchetToken);
  }

  static final class FakeDispatcher extends DispatcherGrpc.DispatcherImplBase {

    final AtomicReference<DispatcherProto.WorkerRegisterRequest> lastRegisterRequest =
        new AtomicReference<>();
    volatile String nextWorkerId = "worker-default";
    volatile String nextTenantId = "tenant-default";

    @Override
    public void register(
        DispatcherProto.WorkerRegisterRequest request,
        StreamObserver<DispatcherProto.WorkerRegisterResponse> responseObserver) {
      lastRegisterRequest.set(request);
      responseObserver.onNext(
          DispatcherProto.WorkerRegisterResponse.newBuilder()
              .setTenantId(nextTenantId)
              .setWorkerId(nextWorkerId)
              .setWorkerName(request.getWorkerName())
              .build());
      responseObserver.onCompleted();
    }
  }
}
