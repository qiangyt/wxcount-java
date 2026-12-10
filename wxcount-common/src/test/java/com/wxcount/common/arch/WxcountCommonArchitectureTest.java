/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.arch;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WxcountCommonArchitectureTest {

  private static final Path MODULE_POM = Path.of("pom.xml");

  private static final Pattern ARTIFACT_ID_PATTERN =
      Pattern.compile("<artifactId>([^<]+)</artifactId>");
  private static final Pattern PARENT_BLOCK_PATTERN =
      Pattern.compile("<parent>.*?</parent>", Pattern.DOTALL);

  private static String readModulePom() {
    assertTrue(
        Files.isRegularFile(MODULE_POM),
        "Module pom.xml not found (expected to be located relative to the surefire working directory): "
            + MODULE_POM.toAbsolutePath());
    try {
      return Files.readString(MODULE_POM);
    } catch (IOException e) {
      throw new UncheckedIOException(
          "Failed to read module pom.xml: " + MODULE_POM.toAbsolutePath(), e);
    }
  }

  @Test
  void pomShouldNotDependOnBusinessModules() {
    String pom = readModulePom();

    String pomWithoutParent = PARENT_BLOCK_PATTERN.matcher(pom).replaceAll("");
    Matcher matcher = ARTIFACT_ID_PATTERN.matcher(pomWithoutParent);
    while (matcher.find()) {
      String artifactId = matcher.group(1);
      assertFalse(
          artifactId.startsWith("tangka-"),
          "wxcount-common must not depend on tangka modules, but found: " + artifactId);
      assertFalse(
          "wxcount-framework".equals(artifactId),
          "wxcount-common must not depend on wxcount-framework");
    }
  }

  @Test
  void pomShouldNotContainNativePlugin() {
    String pom = readModulePom();
    assertFalse(
        pom.contains("native-maven-plugin"),
        "wxcount-common/pom.xml must not contain native-maven-plugin");
  }
}
