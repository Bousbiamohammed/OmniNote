package com.example.model

data class GraphNode(
    val id: Long,
    val title: String,
    val emoji: String,
    val colorHex: String,
    val tags: List<String> = emptyList(),
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var isFixed: Boolean = false,
    val inDegree: Int = 0,
    val outDegree: Int = 0,
    val totalConnections: Int = 0,
    val radius: Float = 24f,
    /** What the node opens: a text note, a drawing or a mind map. Canvas nodes use negative ids. */
    val kind: Int = KIND_NOTE,
    /**
     * The id of the row this node opens, in its own table (notes or canvas_docs). Always positive.
     * Routing uses [kind] plus [refId]; the synthetic node id is only for in-graph identity.
     */
    val refId: Long = id
) {
    companion object {
        const val KIND_NOTE = 0
        const val KIND_DRAWING = 1
        const val KIND_MINDMAP = 2
    }
}

data class GraphEdge(
    val fromNodeId: Long,
    val toNodeId: Long,
    val fromTitle: String,
    val toTitle: String,
    val isBidirectional: Boolean = false
)

data class GraphData(
    val nodes: List<GraphNode> = emptyList(),
    val edges: List<GraphEdge> = emptyList()
)
