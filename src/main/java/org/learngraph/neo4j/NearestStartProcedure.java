package org.learngraph.neo4j;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.neo4j.graphdb.Direction;
import org.neo4j.graphdb.Label;
import org.neo4j.graphdb.Node;
import org.neo4j.graphdb.Relationship;
import org.neo4j.graphdb.RelationshipType;
import org.neo4j.graphdb.ResourceIterator;
import org.neo4j.graphdb.Transaction;
import org.neo4j.procedure.Context;
import org.neo4j.procedure.Description;
import org.neo4j.procedure.Mode;
import org.neo4j.procedure.Name;
import org.neo4j.procedure.Procedure;

/**
 * One reverse walk from the goal. Stops at the first known or basic topic
 * settled under cost 1/weight. Does not rank every candidate.
 */
public class NearestStartProcedure {
    static final Label TOPIC = Label.label("Topic");
    static final RelationshipType DEPENDS = RelationshipType.withName("DEPENDS");

    @Context
    public Transaction tx;

    @Procedure(name = "learngraph.path.nearestStart", mode = Mode.READ)
    @Description("Minimum 1/weight path from a goal back to the nearest known or basic topic. Stops at the first settled start.")
    public Stream<PathRecord> nearestStart(
            @Name("goalId") String goalId,
            @Name("knownTopicIds") List<String> knownTopicIds,
            @Name("graphSpaceId") String graphSpaceId,
            @Name("graphVersionId") String graphVersionId) {
        if (tx == null || goalId == null || goalId.isBlank() || graphSpaceId == null || graphVersionId == null) {
            return Stream.empty();
        }
        Node goal = findTopic(goalId, graphSpaceId, graphVersionId);
        if (goal == null) {
            return Stream.empty();
        }
        Set<String> known = new HashSet<>();
        if (knownTopicIds != null) {
            for (String id : knownTopicIds) {
                if (id != null && !id.isBlank()) {
                    known.add(id);
                }
            }
        }
        List<TopicView> path = NearestStart.search(new NeoTopic(goal, graphSpaceId, graphVersionId), known);
        if (path.isEmpty()) {
            return Stream.empty();
        }
        return Stream.of(PathRecord.from(path));
    }

    private Node findTopic(String id, String graphSpaceId, String graphVersionId) {
        try (ResourceIterator<Node> nodes = tx.findNodes(TOPIC, "id", id)) {
            while (nodes.hasNext()) {
                Node node = nodes.next();
                if (sameVersion(node, graphSpaceId, graphVersionId)) {
                    return node;
                }
            }
        }
        return null;
    }

    static boolean sameVersion(Node node, String graphSpaceId, String graphVersionId) {
        return graphSpaceId.equals(stringProp(node, "graph_space_id"))
                && graphVersionId.equals(stringProp(node, "graph_version_id"));
    }

    static String stringProp(Node node, String key) {
        Object value = node.getProperty(key, null);
        return value instanceof String text ? text : "";
    }

    static boolean basic(Node node) {
        return Boolean.TRUE.equals(node.getProperty("is_basic_topic", false));
    }

    static double weight(Relationship relationship) {
        Object value = relationship.getProperty("weight", null);
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return 0.0;
    }

    public static class PathRecord {
        public List<Map<String, Object>> topics;
        public List<Map<String, Object>> dependencies;
        public List<String> topicIdSequence;

        static PathRecord from(List<TopicView> path) {
            PathRecord record = new PathRecord();
            record.topics = new ArrayList<>(path.size());
            record.topicIdSequence = new ArrayList<>(path.size());
            record.dependencies = new ArrayList<>(Math.max(0, path.size() - 1));
            for (int i = 0; i < path.size(); i++) {
                TopicView topic = path.get(i);
                record.topicIdSequence.add(topic.id());
                Map<String, Object> properties = new HashMap<>();
                properties.put("id", topic.id());
                properties.put("title", topic.title());
                properties.put("description", topic.description());
                properties.put("title_translation_id", topic.titleTranslationId());
                properties.put("description_translation_id", topic.descriptionTranslationId());
                properties.put("is_basic_topic", topic.basic());
                record.topics.add(properties);
                if (i + 1 < path.size()) {
                    Map<String, Object> dependency = new HashMap<>();
                    dependency.put("parentId", topic.id());
                    dependency.put("prerequisiteId", path.get(i + 1).id());
                    record.dependencies.add(dependency);
                }
            }
            return record;
        }
    }

    final class NeoTopic implements TopicView {
        private final Node node;
        private final String graphSpaceId;
        private final String graphVersionId;
        private List<Step> outgoing;

        NeoTopic(Node node, String graphSpaceId, String graphVersionId) {
            this.node = node;
            this.graphSpaceId = graphSpaceId;
            this.graphVersionId = graphVersionId;
        }

        @Override
        public String id() {
            return stringProp(node, "id");
        }

        @Override
        public boolean basic() {
            return NearestStartProcedure.basic(node);
        }

        @Override
        public String title() {
            return stringProp(node, "title");
        }

        @Override
        public String description() {
            return stringProp(node, "description");
        }

        @Override
        public String titleTranslationId() {
            String id = stringProp(node, "title_translation_id");
            return id.isEmpty() ? stringProp(node, "title_key") : id;
        }

        @Override
        public String descriptionTranslationId() {
            String id = stringProp(node, "description_translation_id");
            return id.isEmpty() ? stringProp(node, "description_key") : id;
        }

        @Override
        public List<Step> outgoing() {
            if (outgoing != null) {
                return outgoing;
            }
            List<Step> steps = new ArrayList<>();
            try (ResourceIterator<Relationship> relationships =
                    node.getRelationships(Direction.OUTGOING, DEPENDS).iterator()) {
                while (relationships.hasNext()) {
                    Relationship relationship = relationships.next();
                    Node other = relationship.getEndNode();
                    if (!other.hasLabel(TOPIC) || !sameVersion(other, graphSpaceId, graphVersionId)) {
                        continue;
                    }
                    steps.add(new Step(new NeoTopic(other, graphSpaceId, graphVersionId), weight(relationship)));
                }
            }
            outgoing = steps;
            return outgoing;
        }
    }
}
