
package tfm.runners

import competition_entry.GreedyHeuristicAgent
import games.planetwars.agents.DoNothingAgent
import games.planetwars.agents.PlanetWarsAgent
import games.planetwars.core.GameParams
import games.planetwars.core.Player
import tfm.evaluation.ExperimentRunner
import tfm.evaluation.ExperimentResult
import tfm.agents.GreedyAgent
import java.io.File
import games.planetwars.agents.random.PureRandomAgent
import games.planetwars.agents.random.CarefulRandomAgent
import games.planetwars.agents.random.BetterRandomAgent
import games.planetwars.agents.evo.SimpleEvoAgent

private fun csvRow(vararg values: Any): String =
    values.joinToString(",") {
        "\"${it.toString().replace("\"", "\"\"")}\""
    }

fun main(args: Array<String>) {

    // Experimental configuration
    val params = GameParams(
        numPlanets = 20,
        maxTicks = 2000
    )

    val runner = ExperimentRunner(params)

    // Agent factories
    val createA: () -> PlanetWarsAgent = {
        GreedyAgent()
    }

    val opponents = mapOf<String, () -> PlanetWarsAgent>(
        "do_nothing" to { DoNothingAgent() },
        "pure_random" to { PureRandomAgent() },
        "careful_random" to { CarefulRandomAgent() },
        "better_random" to { BetterRandomAgent() },
        "original_greedy" to { GreedyHeuristicAgent() },
        "simple_evo" to { SimpleEvoAgent() }
    )

    val opponent = args.firstOrNull() ?: "original_greedy"

    val createB = opponents[opponent]
        ?: error("Unknown opponent: $opponent")

    // 50 seeds: from 42 to 91
    val seedCount = args.getOrNull(1)?.toInt() ?: 50

    require(seedCount > 0)

    val seeds = 42L until (42L + seedCount)

    var wins = 0
    var losses = 0
    var draws = 0

    var invalidA = 0
    var invalidB = 0

    // Output file
    val file = File(
        "results/tfm/greedy_vs_${opponent}_${seedCount * 2}_games.csv"
    )

    file.parentFile.mkdirs()

    file.printWriter().use { writer ->

        writer.println(
            "seed,agent1,agent2,focal_player,winner," +
            "ticks,planets1,planets2,ships1,ships2," +
            "avg_decision_time1_ms,avg_decision_time2_ms," +
            "invalid_actions1,invalid_actions2"
        )

        // Record one game
        fun record(
            r: ExperimentResult,
            focalPlayer: Player
        ) {

            when (r.winner) {
                Player.Neutral -> draws++
                focalPlayer -> wins++
                else -> losses++
            }

            invalidA += if (focalPlayer == Player.Player1)
                r.invalidActions1 else r.invalidActions2

            invalidB += if (focalPlayer == Player.Player1)
                r.invalidActions2 else r.invalidActions1

            writer.println(
                csvRow(
                    r.seed,
                    r.agent1,
                    r.agent2,
                    focalPlayer,
                    r.winner,
                    r.ticks,
                    r.planets1,
                    r.planets2,
                    r.ships1,
                    r.ships2,
                    r.avgDecisionTime1Ms,
                    r.avgDecisionTime2Ms,
                    r.invalidActions1,
                    r.invalidActions2
                )
            )
        }

        // Paired evaluation
        for (seed in seeds) {

            // A as Player1, B as Player2
            record(
                runner.runGame(
                    createA(),
                    createB(),
                    seed
                ),
                Player.Player1
            )

            // B as Player1, A as Player2
            record(
                runner.runGame(
                    createB(),
                    createA(),
                    seed
                ),
                Player.Player2
            )
        }
    }

    val total = wins + losses + draws

    println("===== BATCH RESULTS (agent A) =====")
    println("Games: $total")
    println("Wins: $wins (${100.0 * wins / total}%)")
    println("Losses: $losses (${100.0 * losses / total}%)")
    println("Draws: $draws (${100.0 * draws / total}%)")
    println("Invalid actions A: $invalidA")
    println("Invalid actions B: $invalidB")
    println("CSV: ${file.absolutePath}")
}
