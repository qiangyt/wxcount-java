/*
 * Copyright (c) 2026 Yitting Qiang
 * SPDX-License-Identifier: MIT
 */
package com.wxcount.framework.it.support;

import com.wxcount.kailash.sdk.dto.SlotCredentials;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("KailashRedisConnections - redis slot 凭证自适应构造")
class KailashRedisConnectionsTest {

  private static final SlotCredentials USER_PASS =
      new SlotCredentials("slot-slot-ut-sample", "ut-password", null);

  private static final SlotCredentials TOKEN_GROUP = new SlotCredentials(null, null, "ut-jwt");

  @Test
  @DisplayName("裸连态：credentials=null → username null + password 未设 + database 0（本地无密码栈）")
  void nullCredentials_bareConnect() {
    LettuceConnectionFactory factory =
        KailashRedisConnections.connectionFactory("redis://localhost:6379", null, null);

    assertThat(factory.getStandaloneConfiguration().getHostName()).isEqualTo("localhost");
    assertThat(factory.getStandaloneConfiguration().getPort()).isEqualTo(6379);
    assertThat(factory.getStandaloneConfiguration().getUsername()).isNull();
    assertThat(factory.getStandaloneConfiguration().getPassword()).isEqualTo(RedisPassword.none());
    assertThat(factory.getStandaloneConfiguration().getDatabase()).isZero();
  }

  @Test
  @DisplayName("认证态：credentials=userPass 组 → username+password 同设（远端认证栈，缺 username 即 WRONGPASS）")
  void userPassCredentials_setsBoth() {
    LettuceConnectionFactory factory =
        KailashRedisConnections.connectionFactory("redis://192.168.6.143:46379", USER_PASS, "0");

    assertThat(factory.getStandaloneConfiguration().getHostName()).isEqualTo("192.168.6.143");
    assertThat(factory.getStandaloneConfiguration().getPort()).isEqualTo(46379);
    assertThat(factory.getStandaloneConfiguration().getUsername()).isEqualTo("slot-slot-ut-sample");
    assertThat(factory.getStandaloneConfiguration().getPassword())
        .isEqualTo(RedisPassword.of("ut-password"));
  }

  @Test
  @DisplayName("resourceName=dbIndex 十进制串 → database 落 dbIndex（fork 隔离设计）")
  void numericResourceName_setsDatabase() {
    LettuceConnectionFactory factory =
        KailashRedisConnections.connectionFactory("redis://localhost:6379", null, "3");

    assertThat(factory.getStandaloneConfiguration().getDatabase()).isEqualTo(3);
  }

  @Test
  @DisplayName("认证态 + dbIndex：双态叠加（远端栈 slot 标准形态——userPass 组 + dbIndex 同时生效）")
  void userPassAndDbIndex_bothApplied() {
    LettuceConnectionFactory factory =
        KailashRedisConnections.connectionFactory("redis://192.168.6.143:46379", USER_PASS, "7");

    assertThat(factory.getStandaloneConfiguration().getUsername()).isEqualTo("slot-slot-ut-sample");
    assertThat(factory.getStandaloneConfiguration().getPassword())
        .isEqualTo(RedisPassword.of("ut-password"));
    assertThat(factory.getStandaloneConfiguration().getDatabase()).isEqualTo(7);
  }

  @Test
  @DisplayName("token 组 credentials → IllegalArgumentException fail-fast（不静默退化裸连）")
  void tokenGroupCredentials_failsFast() {
    assertThatThrownBy(
            () ->
                KailashRedisConnections.connectionFactory(
                    "redis://localhost:6379", TOKEN_GROUP, "0"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("username+password");
  }

  @Test
  @DisplayName("返回的 factory 已 afterPropertiesSet（即拿即用，消费方不再补生命周期前半段）")
  void returnedFactory_isInitialized() {
    LettuceConnectionFactory factory =
        KailashRedisConnections.connectionFactory("redis://localhost:6379", null, "1");

    assertThatCode(factory::afterPropertiesSet).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("extractHost(null) → localhost（无 endpoint 退化本机）")
  void extractHost_null_defaultsLocalhost() {
    assertThat(KailashRedisConnections.extractHost(null)).isEqualTo("localhost");
  }

  @Test
  @DisplayName("extractHost 无 scheme（无 //）→ localhost")
  void extractHost_noScheme_defaultsLocalhost() {
    assertThat(KailashRedisConnections.extractHost("localhost:6379")).isEqualTo("localhost");
  }

  @Test
  @DisplayName("extractHost 标准 redis:// URL → 取冒号前 host")
  void extractHost_standardUrl_extractsHost() {
    assertThat(KailashRedisConnections.extractHost("redis://redis.example.com:16379"))
        .isEqualTo("redis.example.com");
  }

  @Test
  @DisplayName("extractHost 有 scheme 无端口 → host 取余串整段")
  void extractHost_urlWithoutPort_returnsWholeRemainder() {
    assertThat(KailashRedisConnections.extractHost("redis://redis.internal"))
        .isEqualTo("redis.internal");
  }

  @Test
  @DisplayName("extractPort(null) → 6379（无 endpoint 退化默认端口）")
  void extractPort_null_defaults6379() {
    assertThat(KailashRedisConnections.extractPort(null)).isEqualTo("6379");
  }

  @Test
  @DisplayName("extractPort 无 scheme（无 //）→ 6379")
  void extractPort_noScheme_defaults6379() {
    assertThat(KailashRedisConnections.extractPort("localhost:16379")).isEqualTo("6379");
  }

  @Test
  @DisplayName("extractPort 标准 redis:// URL → 取冒号后 port")
  void extractPort_standardUrl_extractsPort() {
    assertThat(KailashRedisConnections.extractPort("redis://redis.example.com:16379"))
        .isEqualTo("16379");
  }

  @Test
  @DisplayName("extractPort 有 scheme 无端口 → 6379")
  void extractPort_urlWithoutPort_defaults6379() {
    assertThat(KailashRedisConnections.extractPort("redis://redis.internal")).isEqualTo("6379");
  }
}
