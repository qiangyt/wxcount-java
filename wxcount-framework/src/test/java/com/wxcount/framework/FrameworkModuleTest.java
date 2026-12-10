package com.wxcount.framework;

import com.wxcount.common.CommonMarker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FrameworkModuleTest {

  @Test
  void packagePathShouldExist() {
    assertNotNull(FrameworkModuleTest.class.getPackage());
    assertEquals("com.wxcount.framework", FrameworkModuleTest.class.getPackageName());
  }

  @Test
  void shouldReferenceCommonModule() {

    CommonMarker marker = new CommonMarker();
    assertNotNull(marker);
  }

  @Test
  void frameworkMarkerClassShouldBeLoadable() {
    assertDoesNotThrow(
        () -> {
          Class<?> clazz = Class.forName("com.wxcount.framework.FrameworkMarker");
          Object instance = clazz.getDeclaredConstructor().newInstance();
          assertNotNull(instance);
        });
  }
}
