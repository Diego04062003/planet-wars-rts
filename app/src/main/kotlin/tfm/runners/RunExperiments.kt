package tfm.runners

import competition_entry.GreedyHeuristicAgent
import games.planetwars.agents.DoNothingAgent
import games.planetwars.agents.PlanetWarsAgent
import games.planetwars.agents.UnifiedPlanetWarsAgent
import games.planetwars.agents.asUnified
import games.planetwars.agents.evo.SimpleEvoAgent
import games.planetwars.agents.random.*
import games.planetwars.core.GameParams
import games.planetwars.core.Player
import tfm.agents.GreedyAgent
import tfm.evaluation.ExperimentResult
import tfm.evaluation.ExperimentRunner
import tfm.observation.Observability
import tfm.observation.MidpointHiddenInfoSampler
import java.io.File
import java.time.Instant
import java.util.UUID

private data class AgentSpec(
    val stochastic: Boolean,
    val create: (GameParams) -> UnifiedPlanetWarsAgent
)

// All legacy agents use exactly the same deterministic imputation policy.
private fun legacyAgent(stochastic: Boolean, create: () -> PlanetWarsAgent): AgentSpec =
    AgentSpec(stochastic) { params -> create().asUnified(MidpointHiddenInfoSampler(params)) }

private fun csvRow(vararg values: Any): String = values.joinToString(",") {
    "\"${it.toString().replace("\"", "\"\"")}\""
}

private fun git(vararg args: String): String = try {
    val process = ProcessBuilder(listOf("git") + args).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().use { it.readText().trim() }
    if (process.waitFor() == 0) output else "unavailable"
} catch (_: Exception) {
    "unavailable"
}

fun main(args: Array<String>) {
    // Existing argument order preserved; additional arguments are optional.
    // opponent count startSeed phase focal scenario repetitions observability
    require(args.size <= 8) { "Expected at most 8 arguments" }
    val opponent = args.getOrNull(0) ?: "original_greedy"
    val seedCount = args.getOrNull(1)?.toInt() ?: 50
    val startSeed = args.getOrNull(2)?.toLong() ?: 42L
    val phase = args.getOrNull(3) ?: "development"
    val focal = args.getOrNull(4) ?: "greedy"
    val scenario = args.getOrNull(5) ?: "standard"
    val observability = Observability.parse(args.getOrNull(7) ?: "full")

    val agents = mapOf(
        "greedy" to legacyAgent(false) { GreedyAgent() },
        "do_nothing" to legacyAgent(false) { DoNothingAgent() },
        "pure_random" to legacyAgent(true) { PureRandomAgent() },
        "careful_random" to legacyAgent(true) { CarefulRandomAgent() },
        "better_random" to legacyAgent(true) { BetterRandomAgent() },
        "original_greedy" to legacyAgent(false) { GreedyHeuristicAgent() },
        "simple_evo" to legacyAgent(true) { SimpleEvoAgent() }
    )
    val a = agents[focal] ?: error("Unknown focal agent: $focal")
    val b = agents[opponent] ?: error("Unknown opponent: $opponent")
    val stochastic = a.stochastic || b.stochastic
    val repetitions = args.getOrNull(6)?.toInt() ?: if (stochastic && phase == "final") 3 else 1
    require(repetitions > 0)
    require(stochastic || repetitions == 1) { "Deterministic matches need only one repetition" }

    val allowed = when (phase) {
        "development" -> 42L..91L
        "validation" -> 100L..149L
        "final" -> 1000L..1099L
        else -> error("Unknown phase: $phase")
    }
    require(seedCount > 0 && startSeed in allowed && seedCount.toLong() <= allowed.last - startSeed + 1) {
        "Seeds must be within $allowed for phase $phase"
    }
    val seeds = startSeed until (startSeed + seedCount)
    val standard = GameParams(numPlanets = 20, maxTicks = 2000)
    val params = when (scenario) {
        "standard" -> standard
        "small_map" -> standard.copy(numPlanets = 10)
        "large_map" -> standard.copy(numPlanets = 30)
        "high_expansion" -> standard.copy(initialNeutralRatio = 0.8)
        "slow_transport" -> standard.copy(transporterSpeed = 1.5)
        else -> error("Unknown scenario: $scenario")
    }

    val budgetMs = 20.0
    val runner = ExperimentRunner(params, budgetMs, observability)
    val commit = git("rev-parse", "HEAD")
    val gitStatus = git("status", "--porcelain", "--untracked-files=normal")
    val warmupSeeds = listOf(9000L, 9001L)
    val runId = Instant.now().toString().replace(":", "-") + "_" + UUID.randomUUID().toString().take(8)
    val directory = File("results/tfm/$phase/$scenario/${observability.cliName}/${focal}_vs_${opponent}/$runId")
    check(directory.mkdirs()) { "Could not create fresh result directory: $directory" }
    val file = File(directory, "games.csv")
    File(directory, "metadata.txt").writeText("""
        run_id=$runId
        phase=$phase
        scenario=$scenario
        observability=${observability.cliName}
        include_transporter_locations=true
        legacy_hidden_info_policy=${if (observability == Observability.PARTIAL) "deterministic_initial_range_midpoint_v1" else "none"}
        latency_scope=getAction_including_agent_adapter_excluding_observation_creation
        focal=$focal
        opponent=$opponent
        map_seed_start=$startSeed
        map_seed_count=$seedCount
        repetitions=$repetitions
        stochastic=$stochastic
        agent_rng=${if (stochastic) "uncontrolled_original_rng" else "not_applicable"}
        warmup_seeds=${warmupSeeds.joinToString(",")}
        warmup_games=${warmupSeeds.size * 2}
        decision_budget_ms=$budgetMs
        execution=synchronous_no_timeout
        game_params=$params
        git_commit=$commit
        git_status=${if (gitStatus.isBlank()) "clean" else gitStatus}
        java_version=${System.getProperty("java.version")}
        java_vm=${System.getProperty("java.vm.name")}
        os=${System.getProperty("os.name")} ${System.getProperty("os.version")} ${System.getProperty("os.arch")}
        processors=${Runtime.getRuntime().availableProcessors()}
    """.trimIndent() + "\n")

    // Warm up both roles in this JVM, without recording these games.
    for (seed in warmupSeeds) {
        runner.runGame(a.create(params), b.create(params), seed)
        runner.runGame(b.create(params), a.create(params), seed)
    }

    var wins = 0
    var losses = 0
    var draws = 0
    var invalidA = 0
    var invalidB = 0

    file.bufferedWriter().use { writer ->
        writer.write(
            "seed,repetition,agent1,agent2,focal_player,winner,ticks,planets1,planets2,ships1,ships2," +
            "avg_decision_time1_ms,avg_decision_time2_ms,invalid_actions1,invalid_actions2," +
            "growth1,growth2,decisions,attempted_actions1,attempted_actions2," +
            "p95_decision_time1_ms,p95_decision_time2_ms,max_decision_time1_ms,max_decision_time2_ms," +
            "over_budget1,over_budget2,observability\n"
        )
        fun record(r: ExperimentResult, focalPlayer: Player, repetition: Int) {
            when (r.winner) {
                Player.Neutral -> draws++
                focalPlayer -> wins++
                else -> losses++
            }
            invalidA += if (focalPlayer == Player.Player1) r.invalidActions1 else r.invalidActions2
            invalidB += if (focalPlayer == Player.Player1) r.invalidActions2 else r.invalidActions1
            writer.write(csvRow(
                r.seed, repetition, r.agent1, r.agent2, focalPlayer, r.winner, r.ticks,
                r.planets1, r.planets2, r.ships1, r.ships2,
                r.avgDecisionTime1Ms, r.avgDecisionTime2Ms, r.invalidActions1, r.invalidActions2,
                r.growth1, r.growth2, r.decisions, r.attemptedActions1, r.attemptedActions2,
                r.p95DecisionTime1Ms, r.p95DecisionTime2Ms, r.maxDecisionTime1Ms, r.maxDecisionTime2Ms,
                r.overBudget1, r.overBudget2, observability.cliName
            ) + "\n")
        }
        for (seed in seeds) {
            for (rep in 1..repetitions) {
                record(runner.runGame(a.create(params), b.create(params), seed), Player.Player1, rep)
                record(runner.runGame(b.create(params), a.create(params), seed), Player.Player2, rep)
            }
            writer.flush()
        }
    }
    val total = wins + losses + draws
    check(total == seedCount * repetitions * 2)
    println("===== BATCH RESULTS ($focal vs $opponent, ${observability.cliName}) =====")
    println("Games: $total")
    println("Wins: $wins (${100.0 * wins / total}%)")
    println("Losses: $losses (${100.0 * losses / total}%)")
    println("Draws: $draws (${100.0 * draws / total}%)")
    println("Invalid actions A: $invalidA")
    println("Invalid actions B: $invalidB")
    println("CSV: ${file.absolutePath}")
    println("Metadata: ${File(directory, "metadata.txt").absolutePath}")
}
