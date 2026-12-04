package org.learngraph.neo4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.neo4j.graphdb.GraphDatabaseService;
import org.neo4j.graphdb.Result;
import org.neo4j.graphdb.Transaction;
import org.neo4j.harness.Neo4j;
import org.neo4j.harness.Neo4jBuilders;

class NearestStartProcedureTest {
    @Test
    void procedureReturnsTheInverseCostPathAndIgnoresAnotherVersion() {
        try (Neo4j neo4j = Neo4jBuilders.newInProcessBuilder()
                .withDisabledServer()
                .withProcedure(NearestStartProcedure.class)
                .build()) {
            GraphDatabaseService db = neo4j.defaultDatabaseService();
            try (Transaction tx = db.beginTx()) {
                tx.execute("""
                        CREATE (goal:Topic {id:'goal', title:'goal', graph_space_id:'space', graph_version_id:'v1', title_key:'legacy-title'})
                        CREATE (mid:Topic {id:'mid', title:'mid', graph_space_id:'space', graph_version_id:'v1'})
                        CREATE (start:Topic {id:'start', title:'start', graph_space_id:'space', graph_version_id:'v1'})
                        CREATE (nearby:Topic {id:'nearby', title:'nearby', graph_space_id:'space', graph_version_id:'v1'})
                        CREATE (other:Topic {id:'start', title:'other-version', graph_space_id:'space', graph_version_id:'v2', is_basic_topic:true})
                        CREATE (unreachable:Topic {id:'unreachable', graph_space_id:'space', graph_version_id:'v1', is_basic_topic:true})
                        WITH goal, mid, start, nearby
                        MATCH (goal:Topic {id:'goal', graph_version_id:'v1'}),
                              (mid:Topic {id:'mid', graph_version_id:'v1'}),
                              (start:Topic {id:'start', graph_version_id:'v1'}),
                              (nearby:Topic {id:'nearby', graph_version_id:'v1'})
                        CREATE (goal)-[:DEPENDS {weight:0.9}]->(mid)
                        CREATE (mid)-[:DEPENDS {weight:0.9}]->(start)
                        CREATE (goal)-[:DEPENDS {weight:0.1}]->(nearby)
                        """);
                tx.commit();
            }

            try (Transaction tx = db.beginTx();
                    Result result = tx.execute(
                            """
                            CALL learngraph.path.nearestStart($goal, $known, $space, $version)
                            YIELD topicIdSequence, topics, dependencies
                            RETURN topicIdSequence, topics, dependencies
                            """,
                            Map.of(
                                    "goal", "goal",
                                    "known", List.of("start", "nearby", "unreachable"),
                                    "space", "space",
                                    "version", "v1"))) {
                assertTrueRow(result);
                tx.commit();
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void assertTrueRow(Result result) {
        assertEquals(true, result.hasNext());
        Map<String, Object> row = result.next();
        assertEquals(List.of("goal", "mid", "start"), row.get("topicIdSequence"));
        List<Map<String, Object>> topics = (List<Map<String, Object>>) row.get("topics");
        assertEquals("legacy-title", topics.get(0).get("title_translation_id"));
        List<Map<String, Object>> dependencies = (List<Map<String, Object>>) row.get("dependencies");
        assertEquals("goal", dependencies.get(0).get("parentId"));
        assertEquals("mid", dependencies.get(0).get("prerequisiteId"));
        assertFalse(result.hasNext());
    }
}
