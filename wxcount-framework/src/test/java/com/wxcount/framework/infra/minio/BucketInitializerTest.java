/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.minio;

import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.SystemException;
import io.minio.BucketExistsArgs;
import io.minio.MinioClient;
import io.minio.RemoveBucketArgs;
import io.minio.errors.ErrorResponseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class BucketInitializerTest {

  private MinioClient minioClient;
  private MinioProperties properties;
  private BucketInitializer initializer;

  @BeforeEach
  void setUp() {
    minioClient = mock(MinioClient.class);
    properties = mock(MinioProperties.class);
    when(properties.getBucket()).thenReturn("test-bucket");
    initializer = new BucketInitializer(minioClient, properties);
  }

  @Test
  @DisplayName("createBucket: bucketName=null -> 400 INVALID_ARGUMENT")
  void createBucket_blankBucketName_throws() throws Exception {
    assertThrows(BadRequestException.class, () -> initializer.createBucket(null));
    assertThrows(BadRequestException.class, () -> initializer.createBucket(""));

    verifyNoInteractions(minioClient);
  }

  @Test
  @DisplayName("createBucket: bucket already exists -> idempotent skip")
  void createBucket_alreadyExists_skips() throws Exception {
    when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);
    initializer.createBucket("existing-bucket");

    org.mockito.ArgumentCaptor<io.minio.BucketExistsArgs> existsCaptor =
        org.mockito.ArgumentCaptor.forClass(io.minio.BucketExistsArgs.class);
    verify(minioClient).bucketExists(existsCaptor.capture());
    org.junit.jupiter.api.Assertions.assertEquals(
        "existing-bucket", existsCaptor.getValue().bucket());
    verifyNoMoreInteractions(minioClient);
  }

  @Test
  @DisplayName("deleteBucket: bucketName=null -> 400 INVALID_ARGUMENT")
  void deleteBucket_blankBucketName_throws() throws Exception {
    assertThrows(BadRequestException.class, () -> initializer.deleteBucket(null));
    assertThrows(BadRequestException.class, () -> initializer.deleteBucket(""));

    verifyNoInteractions(minioClient);
  }

  @Test
  @DisplayName("deleteBucket: NoSuchBucket treated as success (idempotent)")
  void deleteBucket_noSuchBucket_isIdempotent() throws Exception {
    ErrorResponseException noSuchBucket = mock(ErrorResponseException.class);
    when(noSuchBucket.getMessage()).thenReturn("NoSuchBucket: The specified bucket does not exist");
    doThrow(noSuchBucket).when(minioClient).removeBucket(any(RemoveBucketArgs.class));

    initializer.deleteBucket("nonexistent-bucket");

    ArgumentCaptor<RemoveBucketArgs> captor = ArgumentCaptor.forClass(RemoveBucketArgs.class);
    verify(minioClient).removeBucket(captor.capture());
    assertEquals("nonexistent-bucket", captor.getValue().bucket());
  }

  @Test
  @DisplayName("deleteBucket: other exception -> SystemException (INFRA-5001)")
  void deleteBucket_otherException_throws() throws Exception {
    ErrorResponseException otherError = mock(ErrorResponseException.class);
    when(otherError.getMessage()).thenReturn("SomeOtherError: internal error");
    doThrow(otherError).when(minioClient).removeBucket(any(RemoveBucketArgs.class));

    SystemException ex =
        assertThrows(SystemException.class, () -> initializer.deleteBucket("some-bucket"));
    assertEquals("INFRA-5001", ex.getErrorCode().code());
  }

  @Test
  @DisplayName("deleteBucket: successful delete -> calls removeBucket")
  void deleteBucket_success() throws Exception {
    initializer.deleteBucket("test-bucket");
    org.mockito.ArgumentCaptor<io.minio.RemoveBucketArgs> removeCaptor =
        org.mockito.ArgumentCaptor.forClass(io.minio.RemoveBucketArgs.class);
    verify(minioClient).removeBucket(removeCaptor.capture());
    org.junit.jupiter.api.Assertions.assertEquals("test-bucket", removeCaptor.getValue().bucket());
  }
}
