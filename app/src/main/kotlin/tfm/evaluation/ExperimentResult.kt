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
    val invalidActions2: Int,
    val growth1: Double,
    val growth2: Double,
    val decisions: Int,
    val attemptedActions1: Int,
    val attemptedActions2: Int,
    val p95DecisionTime1Ms: Double,
    val p95DecisionTime2Ms: Double,
    val maxDecisionTime1Ms: Double,
    val maxDecisionTime2Ms: Double,
    val overBudget1: Int,
    val overBudget2: Int
)
