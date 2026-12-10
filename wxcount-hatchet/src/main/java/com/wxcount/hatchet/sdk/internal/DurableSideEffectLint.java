/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.DurableTask;
import com.wxcount.hatchet.sdk.Workflow;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;

@SuppressWarnings({
  "PMD.AvoidCatchingGenericException",
  "PMD.NcssCount",
  "PMD.CognitiveComplexity",
  "PMD.CyclomaticComplexity"
})
@SuppressFBWarnings({"REC_CATCH_EXCEPTION", "DB_DUPLICATE_SWITCH_CLAUSES"})
public final class DurableSideEffectLint {

  private DurableSideEffectLint() {}

  private static final List<String> IO_PREFIXES =
      List.of(
          "java/sql/",
          "javax/sql/",
          "java/net/",
          "jakarta/persistence/",
          "javax/persistence/",
          "org/springframework/jdbc/",
          "org/springframework/web/client/",
          "org/springframework/http/",
          "okhttp3/",
          "org/apache/http/",
          "redis/clients/",
          "io/minio/",
          "co/elastic/");

  public static List<DurableSideEffectFinding> lint(Class<?> workflowClass) {
    if (workflowClass == null) {
      return List.of();
    }
    if (workflowClass.getAnnotation(Workflow.class) == null) {
      return List.of();
    }
    boolean hasDurable = false;
    String firstActionId = "";
    for (java.lang.reflect.Method m : workflowClass.getDeclaredMethods()) {
      DurableTask dt = m.getAnnotation(DurableTask.class);
      if (dt != null) {
        hasDurable = true;
        if (firstActionId.isEmpty()) {
          firstActionId = dt.actionId();
        }
      }
    }
    if (!hasDurable) {
      return List.of();
    }

    String resourceName = workflowClass.getName().replace('.', '/') + ".class";
    java.io.InputStream in = workflowClass.getResourceAsStream('/' + resourceName);
    if (in == null) {

      return List.of();
    }

    try (in) {
      return scanConstantPool(in, firstActionId);
    } catch (Exception e) {

      return List.of();
    }
  }

  private static List<DurableSideEffectFinding> scanConstantPool(
      java.io.InputStream in, String actionId) throws java.io.IOException {
    java.io.DataInputStream dis = new java.io.DataInputStream(in);

    int magic = dis.readInt();
    if (magic != 0xCAFEBABE) {
      return List.of();
    }

    dis.readUnsignedShort();
    dis.readUnsignedShort();

    int constantPoolCount = dis.readUnsignedShort();
    List<DurableSideEffectFinding> findings = new java.util.ArrayList<>();

    int i = 1;
    while (i < constantPoolCount) {
      int tag = dis.readUnsignedByte();
      switch (tag) {
        case 1:
          int length = dis.readUnsignedShort();
          byte[] bytes = new byte[length];
          dis.readFully(bytes);
          String utf8 = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
          String normalized = utf8;

          if (normalized.startsWith("L") && normalized.endsWith(";")) {
            normalized = normalized.substring(1, normalized.length() - 1);
          }
          for (String prefix : IO_PREFIXES) {
            if (normalized.startsWith(prefix)) {
              findings.add(new DurableSideEffectFinding(actionId, utf8));
              break;
            }
          }
          break;
        case 3:
        case 4:
          dis.readInt();
          break;
        case 5:
        case 6:
          dis.readLong();
          i++;
          break;
        case 7:
        case 8:
        case 16:
        case 19:
        case 20:
          dis.readUnsignedShort();
          break;
        case 9:
        case 10:
        case 11:
        case 12:
          dis.readUnsignedShort();
          dis.readUnsignedShort();
          break;
        case 15:
          dis.readUnsignedByte();
          dis.readUnsignedShort();
          break;
        case 17:
        case 18:
          dis.readUnsignedShort();
          dis.readUnsignedShort();
          break;
        default:

          return findings;
      }
      i++;
    }

    return findings;
  }
}
