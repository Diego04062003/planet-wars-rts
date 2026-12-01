package tfm.evaluation

import games.planetwars.agents.PlanetWarsAgent
import games.planetwars.core.*

class ExperimentRunner(
    private val params: GameParams
) {

    fun runGame(
        agent1: PlanetWarsAgent,
        agent2: PlanetWarsAgent,
        seed: Long
    ): ExperimentResult {

        // Generate the initial game state
        val initialState = GameStateFactory(
            params,
            seed
        ).createGame()

        var invalidActions1 = 0
        var invalidActions2 = 0

        val model = ForwardModel(initialState, params) { event ->
            when (event.player) {
                Player.Player1 -> invalidActions1++
                Player.Player2 -> invalidActions2++
                else -> Unit
            }
        }

        // Initialize both agents
        agent1.prepareToPlayAs(Player.Player1, params)
        agent2.prepareToPlayAs(Player.Player2, params)

        var totalTime1 = 0L
        var totalTime2 = 0L
        var decisions = 0

        // Main game loop
        while (!model.isTerminal()) {

            val state1 = model.state.deepCopy()
            val state2 = model.state.deepCopy()

            // Agent 1 decision
            val start1 = System.nanoTime()
            val action1 = agent1.getAction(state1)
            totalTime1 += System.nanoTime() - start1

            // Agent 2 decision
            val start2 = System.nanoTime()
            val action2 = agent2.getAction(state2)
            totalTime2 += System.nanoTime() - start2

            // Apply both actions
            model.step(
                mapOf(
                    Player.Player1 to action1,
                    Player.Player2 to action2
                )
            )

            decisions++
        }

        val finalState = model.state

        // Notify agents that the game has finished
        agent1.processGameOver(finalState.deepCopy())
        agent2.processGameOver(finalState.deepCopy())

        return ExperimentResult(
            seed = seed,
            agent1 = agent1.getAgentType(),
            agent2 = agent2.getAgentType(),
            winner = model.getLeader(),
            ticks = finalState.gameTick,

            planets1 = finalState.planets.count {
                it.owner == Player.Player1
            },

            planets2 = finalState.planets.count {
                it.owner == Player.Player2
            },

            ships1 = model.getShips(Player.Player1),
            ships2 = model.getShips(Player.Player2),

            avgDecisionTime1Ms =
                totalTime1.toDouble() /
                maxOf(decisions, 1) / 1_000_000,

            avgDecisionTime2Ms =
                totalTime2.toDouble() /
                maxOf(decisions, 1) / 1_000_000,

            invalidActions1 = invalidActions1,
            invalidActions2 = invalidActions2
        )
    }
}