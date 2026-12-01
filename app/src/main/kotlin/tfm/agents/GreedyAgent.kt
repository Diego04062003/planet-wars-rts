
package tfm.agents

import games.planetwars.agents.Action
import games.planetwars.agents.PlanetWarsPlayer
import games.planetwars.core.GameState
import games.planetwars.core.Planet
import games.planetwars.core.Player
import kotlin.math.floor

class GreedyAgent : PlanetWarsPlayer() {

    private fun arrivalTicks(
        distance: Double,
        target: Planet
    ): Int {

        if (distance < target.radius) return 1

        return floor(
            (distance - target.radius) /
            params.transporterSpeed
        ).toInt() + 2
    }

    override fun getAction(gameState: GameState): Action {

        // Available source planets
        val sources = gameState.planets.filter {
            it.owner == player &&
            it.transporter == null &&
            it.nShips > 0.0
        }

        // Neutral and enemy planets
        val targets = gameState.planets.filter {
            it.owner != player
        }

        // Group active fleets by destination
        val fleetsByTarget = gameState.planets
            .mapNotNull { it.transporter }
            .groupBy { it.destinationIndex }

        val remainingTicks =
            params.maxTicks - gameState.gameTick + 1

        var bestAction = Action.doNothing()
        var bestScore = 0.0

        for (target in targets) {

            val incoming =
                fleetsByTarget[target.id].orEmpty()

            // Avoid redundant attacks
            if (incoming.any { it.owner == player }) {
                continue
            }

            for (source in sources) {

                val travel = arrivalTicks(
                    source.position.distance(target.position),
                    target
                )

                // Ignore attacks that arrive too late
                if (travel > remainingTicks) continue

                // Estimate incoming enemy reinforcements
                val enemyIncoming = incoming.filter {
                    it.owner == player.opponent() &&
                    arrivalTicks(
                        it.s.distance(target.position),
                        target
                    ) <= travel
                }.sumOf { it.nShips }

                // Estimate production during travel
                val growth = if (
                    target.owner != Player.Neutral ||
                    enemyIncoming > 0.0
                ) {
                    target.growthRate * travel
                } else {
                    0.0
                }

                // Estimate required attacking force
                val required =
                    target.nShips +
                    growth +
                    enemyIncoming +
                    1.0

                // Keep 25% of the source ships
                val available = source.nShips * 0.75

                if (required > available) continue

                // Enemy planets have additional strategic value
                val strategicValue = target.growthRate *
                    if (target.owner == Player.Neutral)
                        1.0 else 2.0

                // Evaluate the candidate action
                val score =
                    strategicValue / (required * travel)

                if (score > bestScore) {

                    bestScore = score

                    bestAction = Action(
                        player,
                        source.id,
                        target.id,
                        required
                    )
                }
            }
        }

        return bestAction
    }

    override fun getAgentType(): String =
        "TFM Greedy Agent"
}
