package tfm.evaluation

import competition_entry.GreedyHeuristicAgent
import games.planetwars.agents.asUnified
import games.planetwars.core.*
import tfm.agents.GreedyAgent
import tfm.observation.MidpointHiddenInfoSampler
import tfm.observation.Observability
import tfm.observation.observationFor
import util.Vec2d
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertNotNull

class ObservabilityTest {
    private val params = GameParams(numPlanets = 20, maxTicks = 2000)

    private fun fixture(): GameState = GameState(listOf(
        Planet(Player.Player1, 21.0, Vec2d(10.0, 10.0), 0.05, 10.0,
            Transporter(Vec2d(15.0, 10.0), Vec2d(1.0, 0.0), Player.Player1, 0, 1, 7.0), 0),
        Planet(Player.Player2, 91.0, Vec2d(100.0, 10.0), 0.08, 16.0,
            Transporter(Vec2d(95.0, 10.0), Vec2d(-1.0, 0.0), Player.Player2, 1, 0, 37.0), 1),
        Planet(Player.Neutral, 13.0, Vec2d(50.0, 80.0), 0.04, 8.0, null, 2)
    ), 42)

    @Test
    fun fullObservationPreservesAllInformation() {
        val state = fixture()
        for (player in listOf(Player.Player1, Player.Player2)) {
            val observation = observationFor(state, player, Observability.FULL)
            val reconstructed = GameStateReconstructor(MidpointHiddenInfoSampler(params)).reconstruct(observation)
            assertEquals(state, reconstructed)
        }
    }

    @Test
    fun partialObservationHidesShipsForBothRoles() {
        val state = fixture()
        for (player in listOf(Player.Player1, Player.Player2)) {
            val obs = observationFor(state, player, Observability.PARTIAL)
            for (p in obs.observedPlanets) {
                val actual = state.planets[p.id]
                assertEquals(actual.owner, p.owner)
                assertEquals(actual.position, p.position)
                assertEquals(actual.growthRate, p.growthRate)
                assertEquals(actual.radius, p.radius)
                if (p.owner == player) assertEquals(actual.nShips, p.nShips)
                else assertNull(p.nShips)
                if (actual.transporter != null) {
                    val fleet = assertNotNull(p.transporter)
                    assertEquals(actual.transporter!!.destinationIndex, fleet.destinationIndex)
                    if (p.owner == player && fleet.owner == player) assertEquals(actual.transporter!!.nShips, fleet.nShips)
                    else assertNull(fleet.nShips)
                }
            }
        }
    }

    @Test
    fun partialBeliefsDoNotDependOnHiddenTrueCounts() {
        val state = fixture()
        val modified = state.deepCopy()
        modified.planets[1].nShips = 9999.0
        modified.planets[1].transporter = modified.planets[1].transporter!!.copy(nShips = 8888.0)
        modified.planets[2].nShips = 999.0
        val reconstructor = GameStateReconstructor(MidpointHiddenInfoSampler(params))
        fun belief(s: GameState) = reconstructor.reconstruct(observationFor(s, Player.Player1, Observability.PARTIAL))
        assertEquals(belief(state), belief(modified))
        assertEquals(11.0, belief(state).planets[1].nShips)
        assertEquals(5.5, belief(state).planets[1].transporter!!.nShips)
        assertEquals(21.0, belief(state).planets[0].nShips)
    }

    @Test
    fun deterministicPartialMatchesRepeat() {
        val runner = ExperimentRunner(params, observability = Observability.PARTIAL)
        fun run() = runner.runGame(
            GreedyAgent().asUnified(MidpointHiddenInfoSampler(params)),
            GreedyHeuristicAgent().asUnified(MidpointHiddenInfoSampler(params)), 42L
        ).copy(avgDecisionTime1Ms = 0.0, avgDecisionTime2Ms = 0.0,
            p95DecisionTime1Ms = 0.0, p95DecisionTime2Ms = 0.0,
            maxDecisionTime1Ms = 0.0, maxDecisionTime2Ms = 0.0, overBudget1 = 0, overBudget2 = 0)
        assertEquals(run(), run())
    }
}
