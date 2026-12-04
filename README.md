# learngraph-path

Neo4j procedure for LearnGraph's public path search.

`learngraph.path.nearestStart` walks outgoing `DEPENDS` edges from a goal toward prerequisite topics. Edge cost is `1/weight` (missing or non-positive weight uses `0.5`, so the cost is `2.0`). Known topic ids and topics with `is_basic_topic = true` are starts. The walk stops when the first start is settled. It does not score every candidate.

```cypher
CALL learngraph.path.nearestStart($goalId, $knownTopicIds, $graphSpaceId, $graphVersionId)
YIELD topics, dependencies, topicIdSequence
RETURN topics, dependencies, topicIdSequence
```

The procedure is read-only. Traversal stays on topics with the given `graph_space_id` and `graph_version_id`.

Build with JDK 21:

```bash
gradle test
```

The jar is `build/libs/neo4j-path-0.1.0.jar`. Neo4j loads it from the `plugins` directory. Allow `learngraph.*`.
