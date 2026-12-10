/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.misc;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.SystemException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ManifestFile {

  private ManifestFile() {}

  public static final Pattern CLASSPATH_JAR_NAME_PATTERN =
      Pattern.compile("([a-zA-Z0-9\\-.]+?)-([0-9]+(?:\\.[0-9]+)*).jar");

  @SuppressWarnings({"PMD.UseProperClassLoader", "PMD.LooseCoupling"})
  public static Map<String, String> parseClassPath() {
    ClassLoader cl = Thread.currentThread().getContextClassLoader();
    if (cl == null) {
      cl = ManifestFile.class.getClassLoader();
    }
    try (InputStream ins = cl.getResourceAsStream("META-INF/MANIFEST.MF")) {
      if (ins != null) {
        Manifest mf = new Manifest(ins);
        Attributes attrs = mf.getMainAttributes();
        String cp = attrs.getValue("Class-Path");
        if (cp != null) {
          cp = cp.replace("\n", "");
          Matcher matcher = CLASSPATH_JAR_NAME_PATTERN.matcher(cp);

          @SuppressWarnings("PMD.UseConcurrentHashMap")
          Map<String, String> r = new TreeMap<>();
          while (matcher.find()) {
            r.put(matcher.group(1), matcher.group(2));
          }
          return r;
        }
      }
      return Collections.emptyMap();
    } catch (IOException e) {
      throw new SystemException(SystemErrorCode.INTERNAL_ERROR, "Failed to parse manifest", e);
    }
  }
}
