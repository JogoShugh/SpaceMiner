package lanternfleet

// PILOT RANK: repeat unlocks. Spot the pattern, write it once.

val staircase = asteroid("staircase") {
    rows(
        "S#####",
        ".*####",
        "#.G###",
        "##.G##",
        "###.G#",
        "####.W",
    )
    legend {
        '*' means Ore
    }
}

val pilotFlight = flight {
    repeat(5) {
        go(South)
        mine(East)
    }
    wormhole()
}

val pilotChecks = drydock("Pilot checks") {
    scenario("One pattern, five steps, planet safe") {
        given(staircase)
        fly(pilotFlight)
        then { planet shouldBe Safe }
        then { ore shouldBe 1 }
    }
}
