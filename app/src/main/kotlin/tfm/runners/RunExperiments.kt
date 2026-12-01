package tfm.runners

import competition_entry.GreedyHeuristicAgent
import games.planetwars.agents.DoNothingAgent
import games.planetwars.core.GameParams
import tfm.evaluation.ExperimentRunner

fun main() {

    val params = GameParams(
        numPlanets = 20,
        maxTicks = 2000
    )

    val runner = ExperimentRunner(params)

    val result = runner.runGame(
        agent1 = GreedyHeuristicAgent(),
        agent2 = DoNothingAgent(),
        seed = 42L
    )

    println("===== EXPERIMENT RESULT =====")

    println("Seed: ${result.seed}")
    println("Agent 1: ${result.agent1}")
    println("Agent 2: ${result.agent2}")
    println("Winner: ${result.winner}")
    println("Ticks: ${result.ticks}")
    println("Planets P1: ${result.planets1}")
    println("Planets P2: ${result.planets2}")
    println("Ships P1: ${result.ships1}")
    println("Ships P2: ${result.ships2}")
    println("Decision time P1: ${result.avgDecisionTime1Ms} ms")
    println("Decision time P2: ${result.avgDecisionTime2Ms} ms")
}