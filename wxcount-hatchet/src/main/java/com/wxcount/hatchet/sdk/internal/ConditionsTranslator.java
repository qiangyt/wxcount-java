/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.hatchet.v1.shared.condition.ConditionProto;
import com.wxcount.hatchet.sdk.HatchetArgumentException;
import com.wxcount.hatchet.sdk.MatchCondition;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@SuppressWarnings("PMD.UseConcurrentHashMap")
public final class ConditionsTranslator {

  private static final String AUTO_GROUP_PREFIX = "__auto-";

  private ConditionsTranslator() {}

  public static ConditionProto.TaskConditions translate(List<MatchCondition> conditions) {
    if (conditions == null) {
      throw new HatchetArgumentException("conditions must not be null");
    }

    for (MatchCondition condition : conditions) {
      if (condition == null) {
        throw new HatchetArgumentException("condition must not be null");
      }
    }

    List<String> resolvedGroupIds = resolveGroupIds(conditions);

    Map<String, ConditionProto.Action> groupActions =
        resolveGroupActions(conditions, resolvedGroupIds);

    Map<String, Integer> keyCounts = new HashMap<>();
    List<String> readableDataKeys = new ArrayList<>();
    for (MatchCondition condition : conditions) {
      String baseKey = baseReadableDataKey(condition);
      String key = uniqueKey(baseKey, keyCounts);
      readableDataKeys.add(key);
    }

    List<ConditionProto.ParentOverrideMatchCondition> parentOverrides = new ArrayList<>();
    List<ConditionProto.SleepMatchCondition> sleeps = new ArrayList<>();
    List<ConditionProto.UserEventMatchCondition> userEvents = new ArrayList<>();

    for (int i = 0; i < conditions.size(); i++) {
      MatchCondition condition = conditions.get(i);
      String groupId = resolvedGroupIds.get(i);
      ConditionProto.Action action = groupActions.get(groupId);
      String readableDataKey = readableDataKeys.get(i);

      switch (condition) {
        case MatchCondition.ParentOverrideCondition po ->
            parentOverrides.add(buildParentOverride(po, action, groupId, readableDataKey));
        case MatchCondition.SleepCondition sc ->
            sleeps.add(buildSleep(sc, action, groupId, readableDataKey));
        case MatchCondition.UserEventCondition uc ->
            userEvents.add(buildUserEvent(uc, action, groupId, readableDataKey));
      }
    }

    return ConditionProto.TaskConditions.newBuilder()
        .addAllParentOverrideConditions(parentOverrides)
        .addAllSleepConditions(sleeps)
        .addAllUserEventConditions(userEvents)
        .build();
  }

  private static List<String> resolveGroupIds(List<MatchCondition> conditions) {
    Set<String> occupiedAutoIds = collectOccupiedAutoIds(conditions);

    List<String> result = new ArrayList<>();
    int autoCounter = 1;
    for (MatchCondition condition : conditions) {
      String groupId =
          switch (condition) {
            case MatchCondition.ParentOverrideCondition po -> po.orGroupId();
            case MatchCondition.SleepCondition sc -> sc.orGroupId();
            case MatchCondition.UserEventCondition uc -> uc.orGroupId();
          };
      if (groupId.isEmpty()) {

        while (occupiedAutoIds.contains(AUTO_GROUP_PREFIX + autoCounter)) {
          autoCounter++;
        }
        result.add(AUTO_GROUP_PREFIX + autoCounter);
        autoCounter++;
      } else {
        result.add(groupId);
      }
    }
    return result;
  }

  private static Set<String> collectOccupiedAutoIds(List<MatchCondition> conditions) {
    Set<String> occupied = new HashSet<>();
    for (MatchCondition condition : conditions) {
      String groupId =
          switch (condition) {
            case MatchCondition.ParentOverrideCondition po -> po.orGroupId();
            case MatchCondition.SleepCondition sc -> sc.orGroupId();
            case MatchCondition.UserEventCondition uc -> uc.orGroupId();
          };
      if (!groupId.isEmpty() && groupId.startsWith(AUTO_GROUP_PREFIX)) {
        occupied.add(groupId);
      }
    }
    return occupied;
  }

  private static Map<String, ConditionProto.Action> resolveGroupActions(
      List<MatchCondition> conditions, List<String> resolvedGroupIds) {
    Map<String, ConditionProto.Action> groupActions = new HashMap<>();
    for (int i = 0; i < conditions.size(); i++) {
      MatchCondition condition = conditions.get(i);
      String groupId = resolvedGroupIds.get(i);
      if (condition instanceof MatchCondition.ParentOverrideCondition po) {
        ConditionProto.Action protoAction =
            switch (po.action()) {
              case SKIP -> ConditionProto.Action.SKIP;
              case CANCEL -> ConditionProto.Action.CANCEL;
            };

        groupActions.put(groupId, protoAction);
      }
    }

    for (String groupId : resolvedGroupIds) {
      groupActions.putIfAbsent(groupId, ConditionProto.Action.QUEUE);
    }
    return groupActions;
  }

  private static String baseReadableDataKey(MatchCondition condition) {
    return switch (condition) {
      case MatchCondition.ParentOverrideCondition po ->
          po.parent() + ":" + po.action().name().toLowerCase(Locale.ROOT);
      case MatchCondition.SleepCondition sc -> "sleep:" + sc.duration();
      case MatchCondition.UserEventCondition uc -> uc.eventKey();
    };
  }

  private static String uniqueKey(String baseKey, Map<String, Integer> keyCounts) {
    Integer count = keyCounts.get(baseKey);
    if (count == null) {
      keyCounts.put(baseKey, 1);
      return baseKey;
    }
    keyCounts.put(baseKey, count + 1);
    return baseKey + ":" + (count + 1);
  }

  private static String toEngineGroupId(String logicalGroupId) {
    return UUID.nameUUIDFromBytes(logicalGroupId.getBytes(StandardCharsets.UTF_8)).toString();
  }

  private static ConditionProto.ParentOverrideMatchCondition buildParentOverride(
      MatchCondition.ParentOverrideCondition po,
      ConditionProto.Action action,
      String groupId,
      String readableDataKey) {
    ConditionProto.BaseMatchCondition base =
        ConditionProto.BaseMatchCondition.newBuilder()
            .setReadableDataKey(readableDataKey)
            .setAction(action)
            .setOrGroupId(toEngineGroupId(groupId))
            .setExpression(po.expression())
            .build();
    return ConditionProto.ParentOverrideMatchCondition.newBuilder()
        .setBase(base)
        .setParentReadableId(po.parent())
        .build();
  }

  private static ConditionProto.SleepMatchCondition buildSleep(
      MatchCondition.SleepCondition sc,
      ConditionProto.Action action,
      String groupId,
      String readableDataKey) {
    ConditionProto.BaseMatchCondition base =
        ConditionProto.BaseMatchCondition.newBuilder()
            .setReadableDataKey(readableDataKey)
            .setAction(action)
            .setOrGroupId(toEngineGroupId(groupId))
            .build();
    return ConditionProto.SleepMatchCondition.newBuilder()
        .setBase(base)
        .setSleepFor(sc.duration())
        .build();
  }

  private static ConditionProto.UserEventMatchCondition buildUserEvent(
      MatchCondition.UserEventCondition uc,
      ConditionProto.Action action,
      String groupId,
      String readableDataKey) {
    ConditionProto.UserEventMatchCondition.Builder builder =
        ConditionProto.UserEventMatchCondition.newBuilder()
            .setBase(
                ConditionProto.BaseMatchCondition.newBuilder()
                    .setReadableDataKey(readableDataKey)
                    .setAction(action)
                    .setOrGroupId(toEngineGroupId(groupId))
                    .build())
            .setUserEventKey(uc.eventKey());
    if (!uc.scope().isEmpty()) {
      builder.setEventScope(uc.scope());
    }
    return builder.build();
  }
}
