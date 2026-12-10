/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.hatchet.sdk.internal;

import com.wxcount.hatchet.sdk.StepDefinition;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class DagCycleDetector {

  private DagCycleDetector() {}

  public static String detectCycle(List<StepDefinition> steps) {
    if (steps == null || steps.isEmpty()) {
      return null;
    }

    @SuppressWarnings(
        "PMD.UseConcurrentHashMap")
    Map<String, Set<String>> adjacency = buildGraph(steps);
    @SuppressWarnings(
        "PMD.UseConcurrentHashMap")
    Map<String, Integer> indegree = computeIndegrees(steps, adjacency);

    Set<String> processed = kahnTopologicalSort(adjacency, indegree, steps);
    if (processed.size() == steps.size()) {
      return null;
    }

    Set<String> cyclicNodeSet = extractCyclicNodes(steps, processed);
    @SuppressWarnings(
        "PMD.UseConcurrentHashMap")
    Map<String, Set<String>> cyclicAdjacency = extractCyclicSubgraph(adjacency, cyclicNodeSet);

    List<String> cycle = findCyclePath(steps, cyclicNodeSet, cyclicAdjacency);
    if (cycle == null) {
      return null;
    }
    return String.join(" → ", cycle);
  }

  @SuppressWarnings(
      "PMD.UseConcurrentHashMap")
  private static Map<String, Set<String>> buildGraph(List<StepDefinition> steps) {
    Map<String, Set<String>> adjacency = new HashMap<>();
    for (StepDefinition s : steps) {
      adjacency.put(s.readableId(), new LinkedHashSet<>());
    }

    Set<String> knownIds = new HashSet<>();
    for (StepDefinition s : steps) {
      knownIds.add(s.readableId());
    }

    for (StepDefinition s : steps) {
      for (String parent : s.parents()) {
        if (!knownIds.contains(parent)) {
          continue;
        }
        adjacency.get(parent).add(s.readableId());
      }
    }
    return adjacency;
  }

  @SuppressWarnings(
      "PMD.UseConcurrentHashMap")
  private static Map<String, Integer> computeIndegrees(
      List<StepDefinition> steps, Map<String, Set<String>> adjacency) {
    Map<String, Integer> indegree = new HashMap<>();
    for (StepDefinition s : steps) {
      indegree.put(s.readableId(), 0);
    }
    for (Set<String> children : adjacency.values()) {
      for (String child : children) {
        indegree.merge(child, 1, Integer::sum);
      }
    }
    return indegree;
  }

  private static Set<String> kahnTopologicalSort(
      Map<String, Set<String>> adjacency,
      Map<String, Integer> indegree,
      List<StepDefinition> steps) {
    Deque<String> queue = new ArrayDeque<>();
    for (StepDefinition s : steps) {
      if (indegree.get(s.readableId()) == 0) {
        queue.add(s.readableId());
      }
    }

    Set<String> processed = new HashSet<>();
    while (!queue.isEmpty()) {
      String node = queue.poll();
      processed.add(node);
      for (String child : adjacency.getOrDefault(node, Collections.emptySet())) {
        int d = indegree.get(child) - 1;
        indegree.put(child, d);
        if (d == 0) {
          queue.add(child);
        }
      }
    }
    return processed;
  }

  private static Set<String> extractCyclicNodes(List<StepDefinition> steps, Set<String> processed) {
    Set<String> cyclicNodeSet = new HashSet<>();
    for (StepDefinition s : steps) {
      if (!processed.contains(s.readableId())) {
        cyclicNodeSet.add(s.readableId());
      }
    }
    return cyclicNodeSet;
  }

  @SuppressWarnings(
      "PMD.UseConcurrentHashMap")
  private static Map<String, Set<String>> extractCyclicSubgraph(
      Map<String, Set<String>> adjacency, Set<String> cyclicNodeSet) {
    Map<String, Set<String>> cyclicAdjacency = new HashMap<>();
    for (String node : cyclicNodeSet) {
      Set<String> cyclicChildren = new LinkedHashSet<>();
      for (String child : adjacency.getOrDefault(node, Collections.emptySet())) {
        if (cyclicNodeSet.contains(child)) {
          cyclicChildren.add(child);
        }
      }
      cyclicAdjacency.put(node, cyclicChildren);
    }
    return cyclicAdjacency;
  }

  @SuppressWarnings(
      "PMD.ReturnEmptyCollectionRatherThanNull")

  private static List<String> findCyclePath(
      List<StepDefinition> steps,
      Set<String> cyclicNodeSet,
      Map<String, Set<String>> cyclicAdjacency) {
    for (StepDefinition s : steps) {
      String start = s.readableId();
      if (!cyclicNodeSet.contains(start)) {
        continue;
      }
      List<String> cycle = dfsFindCycle(start, cyclicAdjacency, new ArrayList<>(), new HashSet<>());
      if (cycle != null) {
        return cycle;
      }
    }
    return null;
  }

  @SuppressWarnings(
      "PMD.ReturnEmptyCollectionRatherThanNull")

  private static List<String> dfsFindCycle(
      String node,
      Map<String, Set<String>> cyclicAdjacency,
      List<String> path,
      Set<String> onStack) {
    if (onStack.contains(node)) {
      int idx = path.indexOf(node);
      List<String> cycle = new ArrayList<>(path.subList(idx, path.size()));
      cycle.add(node);
      return cycle;
    }
    path.add(node);
    onStack.add(node);
    for (String child : cyclicAdjacency.getOrDefault(node, Collections.emptySet())) {
      List<String> cycle = dfsFindCycle(child, cyclicAdjacency, path, onStack);
      if (cycle != null) {
        return cycle;
      }
    }
    path.remove(path.size() - 1);
    onStack.remove(node);
    return null;
  }
}
