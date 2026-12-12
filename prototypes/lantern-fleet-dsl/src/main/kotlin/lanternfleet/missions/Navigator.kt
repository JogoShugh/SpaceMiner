package lanternfleet

// NAVIGATOR RANK: if, when and onSight unlock. The ship reacts to what it finds.

val tunnel = asteroid("tunnel") {
    rows(
        "#######O####",
        "S.#G..RG#G.W",
        "############",
    )
}

val navigatorFlight = flight {
    onSight(Grabbot) { jam() }

    repeat(16) {
        when (look(East)) {
            Rock -> mine(East)
            Grabbot if turnsLeft < 10 -> jam()
            Grabbot -> rewrite()
            Ally -> hold()
            Wormhole -> {
                go(East)
                if (gems >= 3) wormhole()
            }
            else -> go(East)
        }
    }
}

val navigatorChecks = drydock("Navigator checks") {
    scenario("The same code handles rock, gems and robots") {
        given(tunnel)
        fly(navigatorFlight)
        then { planet shouldBe Safe }
        then { gems shouldBe 3 }
    }
}
