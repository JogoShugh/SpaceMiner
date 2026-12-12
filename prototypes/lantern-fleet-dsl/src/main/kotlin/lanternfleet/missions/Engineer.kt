package lanternfleet

import kotlin.random.Random

// ENGINEER RANK: loops, generators, rewriting robots, and the Factory Moon.

fun pillarAsteroid(seed: Int, size: Int = 7): Asteroid = asteroid("pillars-$seed") {
    val dice = Random(seed)
    rows(List(size) { r ->
        String(CharArray(size) { c ->
            when {
                r == 0 && c == 0 -> 'S'
                r == size - 1 && c == size - 1 -> 'W'
                r % 2 == 1 && c % 2 == 1 -> if (dice.nextBoolean()) '#' else 'O'
                dice.nextInt(6) == 0 -> 'G'
                else -> '.'
            }
        })
    })
}

val repairBot = rewrite(Grabbot, stopWhen = { harborOre >= 4 }) {
    job = Repair
}

// The Ascendancy's code. Never stops.
val ascendancyFactory = factory {
    while (true) {
        acquire()
        replicate()
    }
}

// The fleet's rewrite. Same machine, with a stop condition.
val fleetFactory = factory {
    while (planetsAreSafe() && enoughForEveryone()) {
        acquire()
        replicate()
    }
}

val engineerChecks = drydock("Engineer checks") {
    scenario("Every asteroid I generate is ready to release") {
        for (seed in 1..10) {
            pillarAsteroid(seed).releaseChecks().filterNot { it.passed } shouldBe emptyList()
        }
    }
    scenario("The fleet factory stops while the planet is still healthy") {
        fleetFactory.planetLost shouldBe false
        fleetFactory.planetHealth shouldBeAtLeast 60
    }
    scenario("A rewritten Grabbot carries ore home to the Harbor") {
        given(asteroid7)
        fly(flight {
            go(East, 2)
            rewrite(using = repairBot)
            repeat(12) { hold() }
        })
        then { grabbotsRewritten shouldBe 1 }
        then { oreDelivered shouldBeAtLeast 1 }
    }
}
