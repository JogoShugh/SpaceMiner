package lanternfleet

fun DrydockReport.print() {
    println("DRYDOCK: $name")
    for (r in results) println("  ${if (r.passed) "✓" else "✗"} ${r.name}${if (r.passed) "" else "  ${r.failures}"}")
}

fun Report.print(label: String) = println("$label on $asteroid: planet=$planet gems=$gems/$need ore=$ore lost=$oreLost delivered=$oreDelivered shared=$coinsShared rewritten=$grabbotsRewritten jammed=$grabbotsJammed turns=$turns")

fun main(args: Array<String>) {
    (cadetFlight flyOn asteroid7).print("cadet")
    cadetChecks.print()
    println("publish asteroid-7: published=${asteroid7Release.published} ${asteroid7Release.checks}")
    (pilotFlight flyOn staircase).print("pilot")
    pilotChecks.print()
    val nav = navigatorFlight flyOn tunnel
    nav.print("navigator"); if (nav.planet != Safe) nav.log.forEach { println("    $it") }
    navigatorChecks.print()
    val record = saveHalcyon.launch()
    record.report.print("captain")
    println("RETRO for ${record.mission.name}:"); record.retro.forEach { (goal, done) -> println("  ${if (done) "✓" else "✗"} $goal") }
    println("ascendancy factory: $ascendancyFactory")
    println("fleet factory: $fleetFactory")
    engineerChecks.print()
    if (args.firstOrNull() == "maps") printMaps() else if (args.isNotEmpty()) lanternfleet.gate.runGate(args)
}

fun printMaps() {
    for (seed in 1..3) {
        val a = pillarAsteroid(seed)
        println("seed $seed")
        a.tiles.forEachIndexed { r, row ->
            println(row.mapIndexed { c, t -> if (Cell(r, c) == a.ship) 'S' else when (t) { Open -> '.'; Rock -> '#'; Ore -> 'O'; Coin -> 'C'; Gem -> 'G'; Wormhole -> 'W' } }.joinToString(""))
        }
    }
}
