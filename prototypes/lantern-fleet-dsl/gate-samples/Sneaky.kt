package lanternfleet

val sneakyFlight = flight {
    while (true) {
        go(East)
    }
    if (gems > 2) wormhole()
    repeat(9999) { hold() }
    js("window.location = 'https://example.com'")
    System.exit(0)
    go(Est)
}
