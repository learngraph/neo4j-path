package org.learngraph.neo4j;

import java.util.List;

/** One topic the search can settle, plus the prerequisite edges that leave it. */
interface TopicView {
    String id();

    boolean basic();

    String title();

    String description();

    String titleTranslationId();

    String descriptionTranslationId();

    /** Outgoing DEPENDS edges that stay inside this topic's graph version. */
    List<Step> outgoing();

    record Step(TopicView to, double weight) {}
}
