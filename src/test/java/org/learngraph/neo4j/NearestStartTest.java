package org.learngraph.neo4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NearestStartTest {
    @Test
    void prefersInverseCostOverFewerHops() {
        Fake strong = topic("start", false);
        Fake mid = topic("mid", false);
        Fake weak = topic("nearby", false);
        Fake goal = topic("goal", false);
        link(goal, mid, 0.9);
        link(mid, strong, 0.9);
        link(goal, weak, 0.1);

        List<String> path = ids(NearestStart.search(goal, Set.of("start", "nearby")));

        assertEquals(List.of("goal", "mid", "start"), path);
        assertEquals(0, weak.expansions, "the losing one-hop start is settled only if it wins");
    }

    @Test
    void stopsBeforeExpandingAWorseBranchOrAnUnreachableBasic() {
        Fake winner = topic("winner", true);
        Fake expensive = topic("expensive", false);
        Fake beyond = topic("beyond", true);
        Fake unreachable = topic("unreachable", true);
        Fake goal = topic("goal", false);
        link(goal, winner, 1.0);
        link(goal, expensive, 0.1);
        link(expensive, beyond, 1.0);

        List<String> path = ids(NearestStart.search(goal, Set.of()));

        assertEquals(List.of("goal", "winner"), path);
        assertEquals(1, goal.expansions);
        assertEquals(0, winner.expansions);
        assertEquals(0, expensive.expansions);
        assertEquals(0, beyond.expansions);
        assertEquals(0, unreachable.expansions);
    }

    @Test
    void goalThatIsAlreadyKnownDoesNotWalk() {
        Fake next = topic("next", true);
        Fake goal = topic("goal", false);
        link(goal, next, 1.0);

        List<String> path = ids(NearestStart.search(goal, Set.of("goal")));

        assertEquals(List.of("goal"), path);
        assertEquals(0, goal.expansions);
        assertEquals(0, next.expansions);
    }

    @Test
    void missingWeightUsesOneOverOneHalf() {
        assertEquals(2.0, NearestStart.costOf(0.0));
        assertEquals(2.0, NearestStart.costOf(Double.NaN));
        assertTrue(Math.abs(NearestStart.costOf(0.9) - (1.0 / 0.9)) < 1e-12);
    }

    private static List<String> ids(List<TopicView> path) {
        return path.stream().map(TopicView::id).toList();
    }

    private static Fake topic(String id, boolean basic) {
        return new Fake(id, basic);
    }

    private static void link(Fake parent, Fake prerequisite, double weight) {
        parent.edges.add(new TopicView.Step(prerequisite, weight));
    }

    private static final class Fake implements TopicView {
        private final String id;
        private final boolean basic;
        private final List<Step> edges = new ArrayList<>();
        private int expansions;

        private Fake(String id, boolean basic) {
            this.id = id;
            this.basic = basic;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public boolean basic() {
            return basic;
        }

        @Override
        public String title() {
            return id;
        }

        @Override
        public String description() {
            return id;
        }

        @Override
        public String titleTranslationId() {
            return "";
        }

        @Override
        public String descriptionTranslationId() {
            return "";
        }

        @Override
        public List<Step> outgoing() {
            expansions++;
            return edges;
        }
    }
}
