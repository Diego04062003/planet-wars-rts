package tfm.evaluation

import games.planetwars.agents.Action
import games.planetwars.agents.UnifiedPlanetWarsAgent
import tfm.observation.Observability
import tfm.observation.observationFor
import games.planetwars.core.*
import kotlin.math.ceil

class ExperimentRunner(
    private val params: GameParams,
    private val decisionBudgetMs: Double = 20.0,
    private val observability: Observability = Observability.FULL
) {
    private fun percentile95(times: List<Long>): Double {
        if (times.isEmpty()) return 0.0
        val sorted = times.sorted()
        return sorted[ceil(0.95 * sorted.size).toInt() - 1] / 1_000_000.0
    }

    fun runGame(
        agent1: UnifiedPlanetWarsAgent,
        agent2: UnifiedPlanetWarsAgent,
        seed: Long
    ): ExperimentResult {
        val initialState = GameStateFactory(params, seed).createGame()
        var invalidActions1 = 0
        var invalidActions2 = 0
        val model = ForwardModel(initialState, params) { event ->
            when (event.player) {
                Player.Player1 -> invalidActions1++
                Player.Player2 -> invalidActions2++
                else -> Unit
            }
        }
        agent1.prepareToPlayAs(Player.Player1, params)
        agent2.prepareToPlayAs(Player.Player2, params)

        val times1 = ArrayList<Long>()
        val times2 = ArrayList<Long>()
        var attemptedActions1 = 0
        var attemptedActions2 = 0

        while (!model.isTerminal()) {
            val observation1 = observationFor(model.state, Player.Player1, observability)
            val observation2 = observationFor(model.state, Player.Player2, observability)

            val start1 = System.nanoTime()
            val action1 = agent1.getAction(observation1)
            val elapsed1 = System.nanoTime() - start1
            times1.add(elapsed1)

            val start2 = System.nanoTime()
            val action2 = agent2.getAction(observation2)
            val elapsed2 = System.nanoTime() - start2
            times2.add(elapsed2)

            if (action1 != Action.DO_NOTHING) attemptedActions1++
            if (action2 != Action.DO_NOTHING) attemptedActions2++

            model.step(mapOf(Player.Player1 to action1, Player.Player2 to action2))
        }

        val finalState = model.state
        agent1.processGameOver(finalState.deepCopy())
        agent2.processGameOver(finalState.deepCopy())

        val owned1 = finalState.planets.filter { it.owner == Player.Player1 }
        val owned2 = finalState.planets.filter { it.owner == Player.Player2 }
        val budgetNs = decisionBudgetMs * 1_000_000

        return ExperimentResult(
            seed = seed,
            agent1 = agent1.getAgentType(),
            agent2 = agent2.getAgentType(),
            winner = model.getLeader(),
            ticks = finalState.gameTick,
            planets1 = owned1.size,
            planets2 = owned2.size,
            ships1 = model.getShips(Player.Player1),
            ships2 = model.getShips(Player.Player2),
            avgDecisionTime1Ms = times1.sum().toDouble() / maxOf(times1.size, 1) / 1_000_000,
            avgDecisionTime2Ms = times2.sum().toDouble() / maxOf(times2.size, 1) / 1_000_000,
            invalidActions1 = invalidActions1,
            invalidActions2 = invalidActions2,
            growth1 = owned1.sumOf { it.growthRate },
            growth2 = owned2.sumOf { it.growthRate },
            decisions = times1.size,
            attemptedActions1 = attemptedActions1,
            attemptedActions2 = attemptedActions2,
            p95DecisionTime1Ms = percentile95(times1),
            p95DecisionTime2Ms = percentile95(times2),
            maxDecisionTime1Ms = (times1.maxOrNull() ?: 0L) / 1_000_000.0,
            maxDecisionTime2Ms = (times2.maxOrNull() ?: 0L) / 1_000_000.0,
            overBudget1 = times1.count { it > budgetNs },
            overBudget2 = times2.count { it > budgetNs }
        )
    }
}
