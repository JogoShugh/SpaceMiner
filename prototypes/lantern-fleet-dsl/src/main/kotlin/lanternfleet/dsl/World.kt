package lanternfleet

@DslMarker
annotation class FleetDsl

// ---------- What can be in a cell ----------

sealed interface Piece
sealed interface Tile : Piece

data object Open : Tile
data object Rock : Tile
data object Ore : Tile
data object Coin : Tile
data object Gem : Tile
data object Wormhole : Tile

data object Grabbot : Piece   // a robot still working for the Ascendancy
data object Ally : Piece      // a Grabbot the fleet rewrote
data object Ship : Piece
data object Edge : Piece      // past the edge of the asteroid

data object Harbor

enum class Heading(val dr: Int, val dc: Int) { North(-1, 0), South(1, 0), East(0, 1), West(0, -1) }

val North = Heading.North
val South = Heading.South
val East = Heading.East
val West = Heading.West

enum class Planet { Safe, Hit }

val Safe = Planet.Safe
val Hit = Planet.Hit

data class Cell(val row: Int, val col: Int)

// ---------- Asteroids ----------

class Asteroid internal constructor(
    val name: String,
    internal val tiles: List<List<Tile>>,
    internal val ship: Cell,
    internal val grabbots: List<Cell>,
) {
    val height: Int get() = tiles.size
    val width: Int get() = tiles.first().size
    val gemCount: Int = tiles.sumOf { row -> row.count { it == Gem } }

    override fun toString() = "Asteroid($name, ${height}x$width, $gemCount gems)"
}

@FleetDsl
class AsteroidBuilder internal constructor(private val name: String) {
    private val lines = mutableListOf<String>()
    private val symbols = mutableMapOf<Char, Piece>(
        '.' to Open, '#' to Rock, 'O' to Ore, 'C' to Coin, 'G' to Gem,
        'W' to Wormhole, 'R' to Grabbot, 'S' to Ship,
    )

    fun rows(vararg rows: String) { lines += rows }
    fun rows(rows: List<String>) { lines += rows }
    fun legend(block: Legend.() -> Unit) = Legend(symbols).block()

    internal fun build(): Asteroid {
        require(lines.isNotEmpty()) { "$name has no rows yet." }
        val width = lines.first().length
        lines.forEachIndexed { r, line ->
            require(line.length == width) { "Row ${r + 1} of $name has ${line.length} cells, but row 1 has $width." }
        }
        var ship: Cell? = null
        val bots = mutableListOf<Cell>()
        val tiles = lines.mapIndexed { r, line ->
            line.mapIndexed { c, symbol ->
                when (val piece = symbols[symbol] ?: error("Row ${r + 1}: I don't know the symbol '$symbol'. Add it to the legend.")) {
                    is Tile -> piece
                    Ship -> { require(ship == null) { "$name has more than one ship." }; ship = Cell(r, c); Open }
                    Grabbot -> { bots += Cell(r, c); Open }
                    Ally, Edge -> error("'$symbol' can't mean $piece on a map.")
                }
            }
        }
        return Asteroid(name, tiles, ship ?: error("$name needs a ship: put an S somewhere."), bots)
    }
}

@FleetDsl
class Legend internal constructor(private val symbols: MutableMap<Char, Piece>) {
    infix fun Char.means(piece: Piece) { symbols[this] = piece }
}

fun asteroid(name: String, build: AsteroidBuilder.() -> Unit): Asteroid =
    AsteroidBuilder(name).apply(build).build()

// ---------- Release checks: "can every gem be reached?" ----------

data class ReleaseCheck(val name: String, val passed: Boolean)

fun Asteroid.releaseChecks(): List<ReleaseCheck> {
    val reached = reachableByFlying()
    fun cellsOf(tile: Tile) = tiles.flatMapIndexed { r, row -> row.indices.filter { row[it] == tile }.map { Cell(r, it) } }
    val gems = cellsOf(Gem)
    val wormholes = cellsOf(Wormhole)
    return listOf(
        ReleaseCheck("Has a wormhole", wormholes.isNotEmpty()),
        ReleaseCheck("Has gems to open it", gems.isNotEmpty()),
        ReleaseCheck("Every gem can be reached", gems.all { it in reached }),
        ReleaseCheck("The wormhole can be reached", wormholes.all { it in reached }),
    )
}

private fun Asteroid.reachableByFlying(): Set<Cell> {
    val seen = mutableSetOf(ship)
    val queue = ArrayDeque(listOf(ship))
    while (queue.isNotEmpty()) {
        val (r, c) = queue.removeFirst()
        for (h in Heading.entries) {
            val next = Cell(r + h.dr, c + h.dc)
            if (next.row in 0..<height && next.col in 0..<width && tiles[next.row][next.col] != Rock && seen.add(next)) queue += next
        }
    }
    return seen
}

class Release internal constructor(val asteroid: Asteroid, val checks: List<ReleaseCheck>) {
    val published: Boolean get() = checks.all { it.passed }
}

/** Publish a world to the Harbor so other ninjas can fly it. Only goes out if every check passes. */
fun publish(asteroid: Asteroid, to: Harbor): Release = Release(asteroid, asteroid.releaseChecks())
