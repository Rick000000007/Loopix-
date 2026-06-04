package com.example.plugins.synths.novasynth.modulation

class ModMatrix {
    companion object {
        // Sources
        const val SRC_NONE = 0
        const val SRC_LFO = 1       // LFO1
        const val SRC_ENV = 2       // FilterEnv
        const val SRC_MOD_ENV = 3
        const val SRC_VELOCITY = 4
        const val SRC_MOD_WHEEL = 5
        const val SRC_AFTERTOUCH = 6
        const val SRC_MPE_PRESSURE = 7
        const val SRC_MPE_TIMBRE = 8
        const val SRC_AMP_ENV = 9
        const val SRC_LFO2 = 18
        const val SRC_LFO3 = 19
        const val SRC_LFO4 = 20

        // Destinations
        const val DST_NONE = 0
        const val DST_PITCH = 1
        const val DST_CUTOFF = 2
        const val DST_RESONANCE = 3
        const val DST_PAN = 4
        const val DST_VOLUME = 5
        const val DST_OSC_A_PITCH = 6
        const val DST_OSC_B_PITCH = 7
        const val DST_OSC_A_LEVEL = 8
        const val DST_OSC_B_LEVEL = 9
        const val DST_SUB_LEVEL = 10
        const val DST_NOISE_LEVEL = 11
    }

    data class Route(
        val source: Int,
        val destination: Int,
        var amount: Float
    )

    val routes = ArrayList<Route>()

    fun clear() {
        routes.clear()
    }

    fun setRoute(source: Int, destination: Int, amount: Float) {
        val existing = routes.find { it.source == source && it.destination == destination }
        if (existing != null) {
            existing.amount = amount
        } else {
            routes.add(Route(source, destination, amount))
        }
    }

    fun getAmountFor(source: Int, destination: Int): Float {
        return routes.find { it.source == source && it.destination == destination }?.amount ?: 0f
    }
}
