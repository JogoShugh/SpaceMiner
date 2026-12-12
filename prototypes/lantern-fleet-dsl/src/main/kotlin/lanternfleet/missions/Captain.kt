package lanternfleet

// CAPTAIN RANK: name your own maneuvers, and plan before you fly.

fun Flight.oreRun() {
    go(East, 2)
    rewrite()
    go(East)
}

fun Flight.firstGem() {
    mine(East)
    go(East, 2)
}

fun Flight.coinAndJam() {
    go(South, 4)
    go(West)
    jam()
}

fun Flight.digAround() {
    mine(North)
    mine(West, 2)
}

fun Flight.secondGem() {
    go(West)
    go(South)
    go(West, 2)
    go(North)
}

fun Flight.thirdGem() {
    go(South)
    go(East, 3)
    go(South)
}

fun Flight.toThePad() {
    go(North, 2)
    go(East, 2)
    go(South)
    go(East)
    go(South)
}

val saveHalcyon = mission("Save Halcyon") {
    target = asteroid7

    plan {
        "Get the ore before the Grabbots" doneWhen { oreLost == 0 }
        "Bring home three gems" doneWhen { gems >= 3 }
        "Wormhole out before impact" doneWhen { escaped }
        "Share every coin" doneWhen { coinsKept == 0 }
    }

    fly {
        oreRun()
        firstGem()
        coinAndJam()
        digAround()
        secondGem()
        thirdGem()
        toThePad()
        wormhole()
        share(coins) at Harbor
    }
}
