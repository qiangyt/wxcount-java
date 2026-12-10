/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.HatchetStateException;
import com.wxcount.hatchet.sdk.Step;
import com.wxcount.hatchet.sdk.StepContext;
import com.wxcount.hatchet.sdk.Workflow;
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
public final class WorkflowDispatcher {

  private static final Class<?> STEP_CONTEXT_CLASS = StepContext.class;

  private final Map<String, DispatchEntry> routes;
  private final Set<String> actionIds;

  @SuppressWarnings({
    "PMD.UseConcurrentHashMap",
    "PMD.CyclomaticComplexity",
    "PMD.AvoidAccessibilityAlteration",
    "PMD.CognitiveComplexity"
  })
  public WorkflowDispatcher(List<Object> workflowBeans) {
    if (workflowBeans == null) {
      throw new HatchetArgumentException("workflowBeans must not be null");
    }
    Map<String, DispatchEntry> built = new HashMap<>();
    Set<String> ids = new LinkedHashSet<>();
    for (Object bean : workflowBeans) {
      if (bean == null) {
        throw new HatchetArgumentException("workflow bean must not be null");
      }
      Class<?> beanClass = bean.getClass();
      Workflow workflow = findWorkflowAnnotation(beanClass);
      if (workflow == null) {
        throw new HatchetArgumentException(
            "Class " + beanClass.getName() + " must be annotated with @Workflow");
      }
      for (Method method : beanClass.getDeclaredMethods()) {
        Step step = method.getAnnotation(Step.class);
        if (step == null) {
          continue;
        }
        validateStepMethod(beanClass, method);

        String actionId =
            step.actionId() == null ? null : step.actionId().toLowerCase(java.util.Locale.ROOT);
        if (actionId == null || actionId.isBlank()) {
          throw new HatchetStateException(
              "Class "
                  + beanClass.getName()
                  + " has @Step method '"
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
                  + " (workflow bean list must have non-overlapping @Step actionIds)");
        }

        method.setAccessible(true);
        built.put(actionId, new DispatchEntry(bean, method));
        ids.add(actionId);
      }
    }
    this.routes = Collections.unmodifiableMap(built);
    this.actionIds = Collections.unmodifiableSet(ids);
    log.info(
        "WorkflowDispatcher initialized: beanCount={} actionIds={}", workflowBeans.size(), ids);
  }

  public Set<String> actionIds() {
    return actionIds;
  }

  public void dispatch(StepContext ctx) {
    dispatchWithResult(ctx);
  }

  @SuppressWarnings({"PMD.PreserveStackTrace", "PMD.CyclomaticComplexity"})
  @SuppressFBWarnings("THROWS_METHOD_THROWS_RUNTIMEEXCEPTION")
  public Object dispatchWithResult(StepContext ctx) {
    if (ctx == null) {
      throw new HatchetArgumentException("ctx must not be null");
    }
    String actionId = ctx.actionId();
    DispatchEntry entry = routes.get(actionId);
    if (entry == null) {
      throw new HatchetStateException(
          "no @Step method registered for actionId '"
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
          "Step method "
              + entry.method().getName()
              + " on "
              + entry.bean().getClass().getName()
              + " threw checked exception (actionId="
              + actionId
              + ")",
          cause);
    } catch (IllegalAccessException e) {
      throw new HatchetStateException(
          "Step method "
              + entry.method().getName()
              + " on "
              + entry.bean().getClass().getName()
              + " not accessible (actionId="
              + actionId
              + ")",
          e);
    }
  }

  private static void validateStepMethod(Class<?> beanClass, Method method) {
    if (method.getParameterCount() != 1
        || !STEP_CONTEXT_CLASS.isAssignableFrom(method.getParameterTypes()[0])) {
      throw new HatchetStateException(
          beanClass.getName()
              + "#"
              + method.getName()
              + " must be 'public ReturnType "
              + method.getName()
              + "(StepContext ctx)' (actual: "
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
