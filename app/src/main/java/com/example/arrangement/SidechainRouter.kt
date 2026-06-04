package com.example.arrangement

class SidechainRouter {
    
    data class SidechainConnection(
        val sourceTrackId: String,
        val destTrackId: String,
        val destPluginId: String,
        val amount: Float
    )

    private val connections = mutableListOf<SidechainConnection>()

    fun addConnection(sourceTrackId: String, destTrackId: String, destPluginId: String, amount: Float) {
        connections.add(SidechainConnection(sourceTrackId, destTrackId, destPluginId, amount))
    }

    fun removeConnection(sourceTrackId: String, destTrackId: String, destPluginId: String) {
        connections.removeAll { 
            it.sourceTrackId == sourceTrackId && 
            it.destTrackId == destTrackId && 
            it.destPluginId == destPluginId 
        }
    }

    fun getConnectionsForDestination(destTrackId: String): List<SidechainConnection> {
        return connections.filter { it.destTrackId == destTrackId }
    }

    fun clearAll() {
        connections.clear()
    }
}
