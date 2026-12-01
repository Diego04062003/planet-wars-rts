package tfm.observation

import games.planetwars.core.*

/** Visibility applies equally to both players. */
enum class Observability(val cliName: String) {
    FULL("full"),
    PARTIAL("partial");

    companion object {
        fun parse(value: String): Observability = entries.firstOrNull { it.cliName == value }
            ?: error("Unknown observability: $value (use full or partial)")
    }
}

/** The original visibility rules, applied to an isolated snapshot of the true state. */
internal fun observationFor(state: GameState, player: Player, mode: Observability): Observation {
    require(player != Player.Neutral)
    val observers = when (mode) {
        Observability.FULL -> setOf(Player.Player1, Player.Player2, Player.Neutral)
        Observability.PARTIAL -> setOf(player)
    }
    return ObservationFactory.create(state.deepCopy(), observers, includeTransporterLocations = true)
}

/**
 * Stateless baseline for legacy GameState agents. These are estimates, not true counts.
 * Midpoints of the original sampler's initial ranges, with no access to the true state.
 * Native observation-based BDI agents can use their own explicit belief representations.
 */
class MidpointHiddenInfoSampler(private val params: GameParams) : HiddenInfoSampler {
    override fun sampleShips(): Double =
        (params.minInitialShipsPerPlanet.toDouble() + params.maxInitialShipsPerPlanet) / 2.0

    override fun sampleTransporterShips(): Double =
        (1.0 + maxOf(1.0, params.maxInitialShipsPerPlanet / 2.0)) / 2.0
}
