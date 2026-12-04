package org.learngraph.neo4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Reverse search from a goal toward known topics and basic topics.
 * Distance is 1/weight. The first settled start is the result.
 */
final class NearestStart {
    static final double MISSING_WEIGHT = 0.5;

    private NearestStart() {}

    static List<TopicView> search(TopicView goal, Set<String> knownIds) {
        if (goal == null) {
            return List.of();
        }
        Set<String> known = knownIds == null ? Set.of() : knownIds;
        if (isStart(goal, known)) {
            return List.of(goal);
        }

        Map<String, Double> bestCost = new HashMap<>();
        Map<String, Integer> bestHops = new HashMap<>();
        Map<String, TopicView> prev = new HashMap<>();
        Set<String> settled = new HashSet<>();
        PriorityQueue<State> queue = new PriorityQueue<>(Comparator
                .comparingDouble((State state) -> state.cost)
                .thenComparingInt(state -> state.hops)
                .thenComparing(state -> state.node.id()));

        bestCost.put(goal.id(), 0.0);
        bestHops.put(goal.id(), 0);
        queue.add(new State(goal, 0.0, 0));

        while (!queue.isEmpty()) {
            State current = queue.poll();
            if (!isBest(current, bestCost, bestHops) || !settled.add(current.node.id())) {
                continue;
            }
            if (isStart(current.node, known)) {
                return pathFrom(goal, current.node, prev);
            }
            for (TopicView.Step step : current.node.outgoing()) {
                TopicView next = step.to();
                if (next == null || settled.contains(next.id())) {
                    continue;
                }
                double nextCost = current.cost + costOf(step.weight());
                int nextHops = current.hops + 1;
                if (!improves(next.id(), nextCost, nextHops, bestCost, bestHops)) {
                    continue;
                }
                bestCost.put(next.id(), nextCost);
                bestHops.put(next.id(), nextHops);
                prev.put(next.id(), current.node);
                queue.add(new State(next, nextCost, nextHops));
            }
        }
        return List.of();
    }

    static double costOf(double weight) {
        if (!(weight > 0.0) || Double.isNaN(weight)) {
            weight = MISSING_WEIGHT;
        }
        return 1.0 / weight;
    }

    private static boolean isStart(TopicView topic, Set<String> known) {
        return topic.basic() || known.contains(topic.id());
    }

    private static boolean isBest(State state, Map<String, Double> bestCost, Map<String, Integer> bestHops) {
        Double cost = bestCost.get(state.node.id());
        Integer hops = bestHops.get(state.node.id());
        return cost != null && hops != null && Double.compare(state.cost, cost) == 0 && state.hops == hops;
    }

    private static boolean improves(
            String id,
            double cost,
            int hops,
            Map<String, Double> bestCost,
            Map<String, Integer> bestHops) {
        Double knownCost = bestCost.get(id);
        if (knownCost == null) {
            return true;
        }
        int costCmp = Double.compare(cost, knownCost);
        if (costCmp < 0) {
            return true;
        }
        if (costCmp > 0) {
            return false;
        }
        return hops < bestHops.get(id);
    }

    private static List<TopicView> pathFrom(TopicView goal, TopicView start, Map<String, TopicView> prev) {
        List<TopicView> reversed = new ArrayList<>();
        TopicView current = start;
        while (current != null) {
            reversed.add(current);
            if (current.id().equals(goal.id())) {
                break;
            }
            current = prev.get(current.id());
        }
        Collections.reverse(reversed);
        return reversed;
    }

    private record State(TopicView node, double cost, int hops) {}
}
