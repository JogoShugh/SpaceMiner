package lanternfleet

// ---------- Rewritten Grabbots ----------

enum class Job { Repair, Guard }

val Repair = Job.Repair
val Guard = Job.Guard

class BotView internal constructor(val harborOre: Int, val turn: Int)

class BotProgram internal constructor(val job: Job, internal val stopWhen: BotView.() -> Boolean)

@FleetDsl
class BotProgramBuilder internal constructor() {
    var job: Job = Repair
}

/**
 * Turn a Grabbot into a Lantern ship. There is no default for [stopWhen]:
 * a rewrite without a stop condition does not compile.
 */
fun rewrite(target: Grabbot, stopWhen: BotView.() -> Boolean, configure: BotProgramBuilder.() -> Unit = {}): BotProgram =
    BotProgram(BotProgramBuilder().apply(configure).job, stopWhen)

internal val StandardRepair = BotProgram(Repair) { harborOre >= 3 }

// ---------- The simulation (same rules as the browser mockup) ----------

internal class FlightAbort(message: String) : RuntimeException(message)

internal enum class Mode { Hunting, Jammed, Helping, Docked }

internal class Bot(var cell: Cell, var mode: Mode, var program: BotProgram? = null)

internal class Sim(val asteroid: Asteroid) {
    val grid: MutableList<MutableList<Tile>> = asteroid.tiles.map { it.toMutableList() }.toMutableList()
    var ship = asteroid.ship
    val bots = asteroid.grabbots.map { Bot(it, Mode.Hunting) }.toMutableList()
    val need = minOf(3, asteroid.gemCount)
    val limit = 40
    var ore = 0; var coins = 0; var gems = 0; var oreLost = 0; var shared = 0
    var delivered = 0; var rewritten = 0; var jammed = 0; var turn = 0
    var done = false; var escaped = false
    val log = mutableListOf<String>()
    private var ops = 0

    fun guard() { if (++ops > 400) throw FlightAbort("Too many commands. Is there a loop that never stops?") }

    private fun inside(c: Cell) = c.row in grid.indices && c.col in grid[0].indices
    fun botAt(c: Cell) = bots.find { it.cell == c }
    fun neighbors(c: Cell) = listOf(North, South, West, East).map { Cell(c.row + it.dr, c.col + it.dc) }.filter(::inside)

    fun pieceAt(c: Cell): Piece = when {
        !inside(c) -> Edge
        else -> botAt(c)?.let { if (it.mode == Mode.Helping || it.mode == Mode.Docked) Ally else Grabbot } ?: grid[c.row][c.col]
    }

    private fun stepToward(bot: Bot): Cell? {
        val seen = mutableSetOf(bot.cell)
        val queue = ArrayDeque<Pair<Cell, Cell?>>().apply { add(bot.cell to null) }
        while (queue.isNotEmpty()) {
            val (cell, first) = queue.removeFirst()
            if (first != null && grid[cell.row][cell.col] == Ore) return first
            for (n in neighbors(cell)) {
                if (n in seen || grid[n.row][n.col] == Rock || n == ship || botAt(n) != null) continue
                seen += n
                queue += n to (first ?: n)
            }
        }
        return null
    }

    private fun dock(bot: Bot, message: String) {
        bot.mode = Mode.Docked
        bots -= bot
        log += message
    }

    fun tick() {
        turn++
        if (turn % 2 == 0) for (bot in bots.toList()) {
            when (bot.mode) {
                Mode.Jammed, Mode.Docked -> continue
                Mode.Helping -> if (bot.program!!.stopWhen(BotView(ore + delivered, turn))) {
                    dock(bot, "A rewritten bot reached its stop condition and flew home to the Harbor."); continue
                }
                Mode.Hunting -> {}
            }
            val next = stepToward(bot)
            if (next == null) {
                if (bot.mode == Mode.Helping) dock(bot, "A rewritten bot found no more ore and flew home to the Harbor.")
                continue
            }
            val previous = bot.cell
            bot.cell = next
            if (grid[next.row][next.col] == Ore) {
                grid[next.row][next.col] = Open
                if (bot.mode == Mode.Hunting) {
                    oreLost++
                    if (bots.size < 10) bots += Bot(previous, Mode.Hunting)
                    log += "A Grabbot grabbed ore and copied itself!"
                } else {
                    delivered++; log += "A rewritten bot carried ore home to the Harbor."
                }
            }
        }
        if (!escaped && turn >= limit) { done = true; log += "Impact! The asteroid reached the planet." }
    }

    fun collect() {
        when (grid[ship.row][ship.col]) {
            Ore -> { ore++; log += "+1 ore for the Harbor" }
            Coin -> { coins++; log += "+1 coin" }
            Gem -> { gems++; log += "+1 gem ($gems/$need)" }
            else -> return
        }
        grid[ship.row][ship.col] = Open
    }

    fun step(h: Heading, mining: Boolean): Boolean {
        val next = Cell(ship.row + h.dr, ship.col + h.dc)
        when {
            !inside(next) -> { log += "Edge of the asteroid."; return false }
            botAt(next) != null -> { log += "A bot is in the way."; return false }
            grid[next.row][next.col] == Rock -> {
                if (!mining) { log += "Bonk! Rock ahead. Try mine($h)."; return false }
                grid[next.row][next.col] = Open; log += "Mined through rock."
            }
            else -> {}
        }
        ship = next
        collect()
        tick()
        return true
    }

    fun report() = Report(
        asteroid = asteroid.name, planet = if (escaped) Safe else Hit, escaped = escaped,
        gems = gems, need = need, ore = ore, oreLost = oreLost, oreDelivered = delivered,
        coinsShared = shared, coinsKept = coins, grabbotsRewritten = rewritten, grabbotsJammed = jammed,
        turns = turn, log = log.toList(),
    )
}

data class Report(
    val asteroid: String,
    val planet: Planet,
    val escaped: Boolean,
    val gems: Int,
    val need: Int,
    val ore: Int,
    val oreLost: Int,
    val oreDelivered: Int,
    val coinsShared: Int,
    val coinsKept: Int,
    val grabbotsRewritten: Int,
    val grabbotsJammed: Int,
    val turns: Int,
    val log: List<String>,
)

// ---------- What a kid's flight code can say ----------

@FleetDsl
class Flight internal constructor(private val sim: Sim) {
    private var sighting: (Flight.() -> Unit)? = null
    private var reacting = false

    val gems: Int get() = sim.gems
    val coins: Int get() = sim.coins
    val ore: Int get() = sim.ore
    val turnsLeft: Int get() = sim.limit - sim.turn

    fun go(heading: Heading, steps: Int = 1) = move(heading, steps, mining = false)
    fun mine(heading: Heading, steps: Int = 1) = move(heading, steps, mining = true)

    fun look(heading: Heading): Piece = sim.pieceAt(Cell(sim.ship.row + heading.dr, sim.ship.col + heading.dc))

    fun jam() = act {
        val bot = sim.neighbors(sim.ship).firstNotNullOfOrNull { c -> sim.botAt(c)?.takeIf { it.mode == Mode.Hunting } }
        if (bot == null) { sim.log += "No Grabbot next to you."; return@act }
        bot.mode = Mode.Jammed; sim.jammed++; sim.log += "Jammed a Grabbot. It stops moving."
        sim.tick()
    }

    fun rewrite(using: BotProgram = StandardRepair) = act {
        val bot = sim.neighbors(sim.ship).firstNotNullOfOrNull { c -> sim.botAt(c)?.takeIf { it.mode == Mode.Hunting || it.mode == Mode.Jammed } }
        if (bot == null) { sim.log += "No Grabbot next to you."; return@act }
        bot.mode = if (using.job == Guard) Mode.Docked else Mode.Helping
        bot.program = using; sim.rewritten++
        sim.log += "Rewrote a Grabbot: acquire() became repair(). It joins the fleet!"
        sim.tick()
    }

    fun hold() = act { sim.tick(); sim.log += "Holding one turn." }

    fun wormhole() = act {
        when {
            sim.pieceAt(sim.ship) != Wormhole -> sim.log += "Fly to the wormhole pad first."
            sim.gems < sim.need -> sim.log += "The wormhole needs ${sim.need} gems. You have ${sim.gems}."
            else -> { sim.escaped = true; sim.done = true; sim.log += "Wormhole open! The asteroid splits apart. Planet safe." }
        }
    }

    /** Runs [reaction] whenever a working Grabbot ends up right next to the ship. */
    fun onSight(piece: Grabbot, reaction: Flight.() -> Unit) { sighting = reaction }

    fun share(amount: Int) = Sharing(amount)

    inner class Sharing internal constructor(private val amount: Int) {
        infix fun at(harbor: Harbor) {
            sim.guard()   // sharing still works after the wormhole: that's when you get home
            val n = amount.coerceIn(0, sim.coins)
            sim.coins -= n; sim.shared += n; sim.log += "Shared $n coins at the Harbor."
        }
    }

    private fun move(heading: Heading, steps: Int, mining: Boolean) = act {
        repeat(steps) {
            if (sim.done || !sim.step(heading, mining)) return@act
            react()
        }
    }

    private inline fun act(body: () -> Unit) {
        sim.guard()
        if (!sim.done) body()
    }

    private fun react() {
        val reaction = sighting ?: return
        if (reacting || sim.done) return
        if (sim.neighbors(sim.ship).none { sim.botAt(it)?.mode == Mode.Hunting }) return
        reacting = true
        try { reaction() } finally { reacting = false }
    }
}

class FlightPlan internal constructor(internal val body: Flight.() -> Unit)

fun flight(body: Flight.() -> Unit) = FlightPlan(body)

infix fun FlightPlan.flyOn(asteroid: Asteroid): Report {
    val sim = Sim(asteroid)
    try {
        Flight(sim).body()
    } catch (e: FlightAbort) {
        sim.log += "⚠ ${e.message}"
    }
    if (!sim.done) sim.log += "Your code finished, but the ship never went through the wormhole."
    return sim.report()
}
