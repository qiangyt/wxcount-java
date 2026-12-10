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
        "未找到模块 pom.xml（期望相对 surefire 工作目录定位）: " + MODULE_POM.toAbsolutePath());
    try {
      return Files.readString(MODULE_POM);
    } catch (IOException e) {
      throw new UncheckedIOException("读取模块 pom.xml 失败: " + MODULE_POM.toAbsolutePath(), e);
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
          artifactId.startsWith("tangka-"), "wxcount-common 不应依赖 tangka 模块，但发现: " + artifactId);
      assertFalse("wxcount-framework".equals(artifactId), "wxcount-common 不应依赖 wxcount-framework");
    }
  }

  @Test
  void pomShouldNotContainNativePlugin() {
    String pom = readModulePom();
    assertFalse(
        pom.contains("native-maven-plugin"), "wxcount-common/pom.xml 不应包含 native-maven-plugin");
  }
}
