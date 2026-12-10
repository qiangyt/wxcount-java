/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.DurableContext;
import com.wxcount.hatchet.sdk.DurableTask;
import com.wxcount.hatchet.sdk.EvictionPolicy;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetErrorCode;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.Workflow;
import com.wxcount.hatchet.sdk.WorkflowBuilder;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class DurableDispatcher {

  private static final Class<?> DURABLE_CONTEXT_CLASS = DurableContext.class;

  private final Map<String, DispatchEntry> routes;
  private final Set<String> actionIds;

  private final Map<String, EvictionPolicy> evictionPolicies;

  @SuppressWarnings({
    "PMD.UseConcurrentHashMap",
    "PMD.CyclomaticComplexity",
    "PMD.AvoidAccessibilityAlteration",
    "PMD.CognitiveComplexity"
  })
  public DurableDispatcher(List<Object> durableBeans) {
    if (durableBeans == null) {
      throw new HatchetArgumentException("durableBeans must not be null");
    }
    Map<String, DispatchEntry> built = new HashMap<>();
    Map<String, EvictionPolicy> policies = new HashMap<>();
    Set<String> ids = new LinkedHashSet<>();
    for (Object bean : durableBeans) {
      if (bean == null) {
        throw new HatchetArgumentException("durable bean must not be null");
      }
      Class<?> beanClass = bean.getClass();
      Workflow workflow = findWorkflowAnnotation(beanClass);
      if (workflow == null) {
        throw new HatchetArgumentException(
            "Class " + beanClass.getName() + " must be annotated with @Workflow");
      }

      EvictionPolicy policy = WorkflowBuilder.resolveEvictionPolicy(workflow);
      for (Method method : beanClass.getDeclaredMethods()) {
        DurableTask durableTask = method.getAnnotation(DurableTask.class);
        if (durableTask == null) {
          continue;
        }
        validateDurableTaskMethod(beanClass, method);
        String actionId = durableTask.actionId();
        if (actionId == null || actionId.isBlank()) {
          throw new HatchetStateException(
              "Class "
                  + beanClass.getName()
                  + " has @DurableTask method '"
                  + method.getName()
                  + "' with blank actionId");
        }
        DispatchEntry existing = built.get(actionId);
        if (existing != null) {
          throw new HatchetStateException(
              "Duplicate actionId '"
                  + actionId
                  + "' registered by both "
                  + existing.bean().getClass().getName()
                  + " and "
                  + beanClass.getName()
                  + " (durable bean list must have non-overlapping @DurableTask actionIds)");
        }

        boolean accessible = method.trySetAccessible();
        if (!accessible) {
          throw new HatchetStateException(
              "@DurableTask method '"
                  + method.getName()
                  + "' on class "
                  + beanClass.getName()
                  + " is not accessible (Java 17+ strong encapsulation); "
                  + "consider making the method public or opening the package with --add-opens");
        }
        built.put(actionId, new DispatchEntry(bean, method));
        policies.put(actionId, policy);
        ids.add(actionId);
      }
    }
    this.routes = Collections.unmodifiableMap(built);
    this.actionIds = Collections.unmodifiableSet(ids);
    this.evictionPolicies = Collections.unmodifiableMap(policies);
    log.info("DurableDispatcher initialized: beanCount={} actionIds={}", durableBeans.size(), ids);
  }

  public Set<String> actionIds() {
    return actionIds;
  }

  public EvictionPolicy evictionPolicy(String actionId) {
    EvictionPolicy policy = evictionPolicies.get(actionId);
    if (policy == null) {
      throw new HatchetStateException(
          "no eviction policy for actionId '"
              + actionId
              + "' (registered actionIds="
              + actionIds
              + "); dispatch must register the actionId before querying its policy");
    }
    return policy;
  }

  public void dispatch(DurableContext ctx) {
    dispatchWithResult(ctx);
  }

  @SuppressWarnings({"PMD.PreserveStackTrace", "PMD.CyclomaticComplexity"})
  @SuppressFBWarnings("THROWS_METHOD_THROWS_RUNTIMEEXCEPTION")
  public Object dispatchWithResult(DurableContext ctx) {
    if (ctx == null) {
      throw new HatchetArgumentException("ctx must not be null");
    }
    String actionId = ctx.actionId();
    DispatchEntry entry = routes.get(actionId);
    if (entry == null) {
      throw new HatchetStateException(
          "no @DurableTask method registered for actionId '"
              + actionId
              + "' (registered actionIds="
              + actionIds
              + ")");
    }
    try {
      return entry.method().invoke(entry.bean(), ctx);
    } catch (InvocationTargetException e) {
      Throwable cause = e.getCause();
      if (cause instanceof RuntimeException re) {
        throw re;
      }
      throw new HatchetStateException(
          "DurableTask method "
              + entry.method().getName()
              + " on "
              + entry.bean().getClass().getName()
              + " threw checked exception (actionId="
              + actionId
              + ")",
          cause);
    } catch (IllegalAccessException e) {
      throw new HatchetStateException(
          "DurableTask method "
              + entry.method().getName()
              + " on "
              + entry.bean().getClass().getName()
              + " not accessible (actionId="
              + actionId
              + ")",
          e);
    }
  }

  private static void validateDurableTaskMethod(Class<?> beanClass, Method method) {
    if (method.getParameterCount() != 1
        || !DURABLE_CONTEXT_CLASS.isAssignableFrom(method.getParameterTypes()[0])) {
      throw new HatchetStateException(
          beanClass.getName()
              + "#"
              + method.getName()
              + " must be 'public ReturnType "
              + method.getName()
              + "(DurableContext ctx)' (actual: "
              + method
              + ")");
    }
    Class<?> returnType = method.getReturnType();

    if (returnType != void.class && returnType.isPrimitive()) {
      throw new HatchetStateException(
          beanClass.getName()
              + "#"
              + method.getName()
              + " return type must be void or non-primitive reference type (actual: "
              + returnType.getName()
              + "); use boxed types (Integer/Boolean/...) instead of primitives");
    }
  }

  private record DispatchEntry(Object bean, Method method) {}

  private static Workflow findWorkflowAnnotation(Class<?> cls) {
    Class<?> cursor = cls;
    while (cursor != null && cursor != Object.class) {
      Workflow w = cursor.getAnnotation(Workflow.class);
      if (w != null) {
        return w;
      }
      cursor = cursor.getSuperclass();
    }
    return null;
  }
}
