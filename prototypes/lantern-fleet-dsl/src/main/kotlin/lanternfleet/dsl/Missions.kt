package lanternfleet

// ---------- Missions with a plan ----------

class PlanStep internal constructor(val goal: String, internal val check: Report.() -> Boolean)

@FleetDsl
class Plan internal constructor() {
    internal val steps = mutableListOf<PlanStep>()
    infix fun String.doneWhen(check: Report.() -> Boolean) { steps += PlanStep(this, check) }
}

@FleetDsl
class MissionBuilder internal constructor(private val name: String) {
    var target: Asteroid? = null
    private var plan = Plan()
    private var flight: FlightPlan? = null

    fun plan(block: Plan.() -> Unit) { plan = Plan().apply(block) }
    fun fly(body: Flight.() -> Unit) { flight = FlightPlan(body) }

    internal fun build() = Mission(
        name,
        target ?: error("Mission $name needs a target asteroid."),
        plan.steps.toList(),
        flight ?: error("Mission $name needs a fly { } block."),
    )
}

class Mission internal constructor(val name: String, val target: Asteroid, val plan: List<PlanStep>, val flight: FlightPlan)

/** The flight recorder: what was planned, and what actually happened. */
class FlightRecord internal constructor(val mission: Mission, val report: Report) {
    val retro: List<Pair<String, Boolean>> = mission.plan.map { it.goal to it.check(report) }
}

fun mission(name: String, build: MissionBuilder.() -> Unit): Mission = MissionBuilder(name).apply(build).build()

fun Mission.launch() = FlightRecord(this, flight flyOn target)

// ---------- The drydock: tests before anything flies ----------

class ScenarioResult internal constructor(val name: String, val failures: List<String>) {
    val passed: Boolean get() = failures.isEmpty()
}

class DrydockReport internal constructor(val name: String, val results: List<ScenarioResult>) {
    val allGreen: Boolean get() = results.all { it.passed }
}

@FleetDsl
class Scenario internal constructor() {
    internal val failures = mutableListOf<String>()
    private var world: Asteroid? = null
    private var report: Report? = null

    fun given(asteroid: Asteroid) { world = asteroid; report = null }
    fun fly(flight: FlightPlan) { report = flight flyOn checkNotNull(world) { "Say given(...) before fly(...)." } }
    fun then(check: Report.() -> Unit) = checkNotNull(report) { "Say fly(...) before then { }." }.check()

    infix fun <T> T.shouldBe(expected: T) {
        if (this != expected) failures += "expected $expected, got $this"
    }

    infix fun <T : Comparable<T>> T.shouldBeAtLeast(minimum: T) {
        if (this < minimum) failures += "expected at least $minimum, got $this"
    }
}

@FleetDsl
class Drydock internal constructor() {
    internal val results = mutableListOf<ScenarioResult>()

    fun scenario(name: String, body: Scenario.() -> Unit) {
        val scenario = Scenario()
        val failures = runCatching { scenario.body() }.fold(
            onSuccess = { scenario.failures },
            onFailure = { scenario.failures + "crashed: ${it.message}" },
        )
        results += ScenarioResult(name, failures)
    }
}

fun drydock(name: String, build: Drydock.() -> Unit) = DrydockReport(name, Drydock().apply(build).results.toList())

// ---------- The Factory Moon ----------

internal class PlanetLost : RuntimeException()

@FleetDsl
class FactoryFloor internal constructor() {
    internal var factories = 1
    internal var ore = 100.0
    internal var health = 100.0

    fun acquire() {
        ore = (ore - factories).coerceAtLeast(0.0)
        health -= factories * 0.8
        if (health <= 0) throw PlanetLost()
    }

    fun replicate() { factories++ }

    fun planetsAreSafe() = health > 70
    fun enoughForEveryone() = ore > 50
}

data class FactoryReport(val factories: Int, val planetHealth: Int, val oreLeft: Int, val planetLost: Boolean)

fun factory(run: FactoryFloor.() -> Unit): FactoryReport {
    val floor = FactoryFloor()
    val lost = try { floor.run(); false } catch (_: PlanetLost) { true }
    return FactoryReport(floor.factories, floor.health.coerceAtLeast(0.0).toInt(), floor.ore.toInt(), lost)
}
