package tfm.evaluation

import games.planetwars.core.Player

data class ExperimentResult(
    val seed: Long,
    val agent1: String,
    val agent2: String,
    val winner: Player,
    val ticks: Int,
    val planets1: Int,
    val planets2: Int,
    val ships1: Double,
    val ships2: Double,
    val avgDecisionTime1Ms: Double,
    val avgDecisionTime2Ms: Double,
    val invalidActions1: Int,
    val invalidActions2: Int
)