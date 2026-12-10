/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.framework.infra.minio;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;
import com.wxcount.common.exception.SystemException;
import com.wxcount.framework.infra.InfraErrorCode;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.errors.ErrorResponseException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;

@Slf4j
public class BucketInitializer implements SmartInitializingSingleton {

  private final MinioClient minioClient;
  private final MinioProperties properties;

  public BucketInitializer(MinioClient minioClient, MinioProperties properties) {
    this.minioClient = minioClient;
    this.properties = properties;
  }

  @Override
  public void afterSingletonsInstantiated() {
    createBucket(properties.getBucket());
  }

  @SuppressWarnings({
    "PMD.AvoidCatchingGenericException",
    "PMD.ConfusingTernary",
    "PMD.ExceptionAsFlowControl"
  })
  public void createBucket(String bucketName) {
    if (bucketName == null || bucketName.isBlank()) {
      throw new BadRequestException(SystemErrorCode.INVALID_ARGUMENT, "bucketName is required");
    }
    try {
      if (minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build())) {
        log.info("MinIO bucket '{}' already exists", bucketName);
        return;
      }
      makeBucketOrIdempotent(bucketName);
    } catch (Exception e) {
      throw new SystemException(
          InfraErrorCode.BUCKET_INIT_FAILED,
          "Failed to create MinIO bucket '" + bucketName + "': " + e.getMessage(),
          e);
    }
  }

  @SuppressWarnings({"PMD.AvoidCatchingGenericException", "PMD.SignatureDeclareThrowsException"})
  @SuppressFBWarnings("THROWS_METHOD_THROWS_CLAUSE_BASIC_EXCEPTION")
  private void makeBucketOrIdempotent(String bucketName) throws Exception {
    try {
      minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
      log.info("MinIO bucket '{}' created", bucketName);
    } catch (ErrorResponseException e) {
      if (isConcurrentCreate(e)) {
        log.info("MinIO bucket '{}' created concurrently by another instance", bucketName);
        return;
      }
      throw e;
    }
  }

  private static boolean isConcurrentCreate(ErrorResponseException e) {
    String msg = e.getMessage();
    return msg != null
        && (msg.contains("BucketAlreadyOwnedByYou") || msg.contains("BucketAlreadyExists"));
  }

  @SuppressWarnings({"PMD.AvoidCatchingGenericException", "PMD.ConfusingTernary"})
  public void deleteBucket(String bucketName) {
    if (bucketName == null || bucketName.isBlank()) {
      throw new BadRequestException(SystemErrorCode.INVALID_ARGUMENT, "bucketName is required");
    }
    try {
      minioClient.removeBucket(io.minio.RemoveBucketArgs.builder().bucket(bucketName).build());
      log.info("MinIO bucket '{}' deleted", bucketName);
    } catch (Exception e) {

      String msg = e.getMessage();
      if (msg != null && msg.contains("NoSuchBucket")) {
        log.info("MinIO bucket '{}' does not exist (idempotent skip)", bucketName);
        return;
      }
      throw new SystemException(
          InfraErrorCode.BUCKET_INIT_FAILED,
          "Failed to delete MinIO bucket '" + bucketName + "': " + e.getMessage(),
          e);
    }
  }
}
