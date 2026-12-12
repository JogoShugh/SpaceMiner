package lanternfleet

// CADET RANK: straight-line code. No ifs, no loops. Tests from day one.

val asteroid7 = asteroid("asteroid-7") {
    rows(
        "S.O.#.G",
        ".#R#...",
        "..O..#C",
        "G#.#O#.",
        "..C....",
        "O#.G#.W",
    )
}

val cadetFlight = flight {
    go(East, 2)        // grab the ore first!
    rewrite()          // the Grabbot next door joins the fleet
    go(East)
    mine(East)         // dig through rock
    go(East, 2)        // gem 1
    go(South, 4)
    go(West)           // a coin on the way
    jam()              // this Grabbot just sleeps
    mine(North)
    mine(West, 2)      // dig around it
    go(West)
    go(South)
    go(West, 2)
    go(North)          // gem 2
    go(South)
    go(East, 3)
    go(South)          // gem 3
    go(North, 2)
    go(East, 2)
    go(South)
    go(East)
    go(South)          // the wormhole pad
    wormhole()
    share(coins) at Harbor
}

val cadetChecks = drydock("Cadet checks") {
    scenario("The planet survives") {
        given(asteroid7)
        fly(cadetFlight)
        then { planet shouldBe Safe }
        then { gems shouldBeAtLeast 3 }
    }
}

val asteroid7Release = publish(asteroid7, to = Harbor)
