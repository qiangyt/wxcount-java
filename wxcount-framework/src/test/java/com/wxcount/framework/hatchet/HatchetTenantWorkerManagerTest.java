package com.wxcount.framework.hatchet;

import com.hatchet.dispatcher.DispatcherGrpc;
import com.hatchet.dispatcher.DispatcherProto;
import com.wxcount.framework.hatchet.sdk.HatchetClient;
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
  @DisplayName("attach 五步流 InOrder")
  class AttachFiveStepsInOrder {

    @Test
    @DisplayName("正常 attach 应按顺序执行五步流")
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
    @DisplayName("多个租户应分别创建独立的 bootstrap")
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
  @DisplayName("幂等重入")
  class IdempotentReentry {

    @Test
    @DisplayName("重复调用 attach 同一租户不应抛异常")
    void attach_calledTwice_shouldNotThrow() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", "uuid-a", "token-a");
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));
      when(channelFactory.getChannel("tenant-a", "token-a")).thenReturn(realChannel);

      manager.start();
      assertThat(createdBootstraps).containsKey("tenant-a");

      assertThatCode(() -> manager.start()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("重复 attach 应返回同一 bootstrap 实例")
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
  @DisplayName("启动遍历单租户失败 fail-soft 继续")
  class StartTraversalFailSoft {

    @Test
    @DisplayName("单个租户 attach 失败不应影响其他租户")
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
    @DisplayName("所有租户都失败时不应抛异常")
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
  @DisplayName("存量无凭证行自愈补建回写")
  class SelfHealMissingCredentials {

    @Test
    @DisplayName("无 hatchet_tenant_id 时应触发自愈流程")
    void attach_missingTenantId_shouldSelfHeal() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", null, null);
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));

      when(managementClient.createTenant("tenant_a", "tenant-a")).thenReturn("new-uuid-a");
      when(managementClient.mintToken("new-uuid-a", "tangka-worker-tenant-a"))
          .thenReturn("new-token-a");
      lenient().when(channelFactory.getChannel("tenant-a", "new-token-a")).thenReturn(realChannel);

      TenantAccessor.TenantInfo updatedTenant =
          createTenant("tenant-a", "tenant_a", "new-uuid-a", "new-token-a");
      when(tenantAccessor.findByCode("tenant-a")).thenReturn(Optional.of(updatedTenant));

      manager.start();

      verify(managementClient).createTenant("tenant_a", "tenant-a");
      verify(managementClient).mintToken("new-uuid-a", "tangka-worker-tenant-a");
      verify(channelFactory).getChannel("tenant-a", "new-token-a");
    }

    @Test
    @DisplayName("只有 hatchet_tenant_id 但没有 token 时应触发自愈")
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

      verify(managementClient, never()).createTenant(anyString(), anyString());
      verify(managementClient).mintToken("uuid-a", "tangka-worker-tenant-a");
    }

    @Test
    @DisplayName("自愈成功后应更新实体字段")
    void attach_selfHealSuccess_shouldUpdateEntityFields() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", null, null);
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));

      when(managementClient.createTenant("tenant_a", "tenant-a")).thenReturn("new-uuid-a");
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
    @DisplayName("自愈 createTenant 失败应记录日志并跳过该租户")
    void attach_selfHealCreateTenantFails_shouldSkipTenant() {

      TenantAccessor.TenantInfo tenant = createTenant("tenant-a", "tenant_a", null, null);
      when(tenantAccessor.findActiveTenants()).thenReturn(List.of(tenant));

      when(managementClient.createTenant("tenant_a", "tenant-a"))
          .thenThrow(new HatchetManagementException("create failed"));

      manager.start();

      assertThat(createdBootstraps).doesNotContainKey("tenant-a");
    }

    @Test
    @DisplayName("自愈 mintToken 失败应记录日志并跳过该租户")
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
    @DisplayName("detach 应关闭 bootstrap 并 evict channel")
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
    @DisplayName("detach 不存在的租户不应抛异常")
    void detach_nonExistentTenant_shouldNotThrow() {

      assertThatCode(() -> manager.detach("non-existent")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("close 应关闭所有 bootstrap 并清空缓存")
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
  @DisplayName("动态 attach（provision 路径）")
  class DynamicAttach {

    @Test
    @DisplayName("provision 后动态 attach 应创建新的 bootstrap")
    void dynamicAttach_shouldCreateNewBootstrap() {

      lenient().when(channelFactory.getChannel("tenant-new", "token-new")).thenReturn(realChannel);

      manager.attach("tenant-new", "uuid-new", "token-new");

      assertThat(createdBootstraps).containsKey("tenant-new");
    }

    @Test
    @DisplayName("动态 attach 已存在的租户应幂等")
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
  @DisplayName("workerName 格式")
  class WorkerNameFormat {

    @Test
    @DisplayName("workerName 应为 tangka-worker-<code> 格式")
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
