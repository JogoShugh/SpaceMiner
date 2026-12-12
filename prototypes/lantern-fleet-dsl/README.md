# Lantern Fleet Kotlin DSL: prototype (reference only)

Written in a cloud session in Dec 2026, before the gates. No tests; not to be copied as-is.
The clean-room build goes Gherkin first on `spaceminer-kotlin-2027`. Read this for the shape of
the kid-facing language, as the Nov 27 spike is read for the HEART server.

- `dsl/World.kt`: worlds as string maps with a legend (`'#' means Rock`), asteroids, release checks.
- `dsl/Flight.kt`: ship programs (`go`, `mine`, `look`, `jam`, `rewrite`, `wormhole`, `share(n) at Harbor`),
  Grabbots, rewrites, and a small game sim ported from the browser mockup (JVM, text output).
- `dsl/Missions.kt`: plans, `doneWhen`, retros, Drydock scenarios (`given`/`fly`/`then`/`shouldBe`),
  and the factory floor.
- `missions/`: one sample per rank: Cadet, Pilot, Navigator, Captain, Engineer.
- `gate/Gatekeeper.kt`: the rank gatekeeper. It parses a kid's file with the Kotlin compiler's PSI and
  refuses any construct or name the rank has not unlocked, with line numbers. `gate-samples/Sneaky.kt`
  shows what it refuses.

Under the ground rules (CLAUDE.md on `spaceminer-kotlin-2027`), the sim belongs to the server: a kid's
program only yields moves, and the server plays them.

Build: Kotlin 2.5.0, JDK 21, Gradle 8.14. `gradle run` prints each mission's report;
`gradle run --args="maps"` prints the maps; any other args are files for the gatekeeper.
Deck that walks through it: https://claude.ai/artifact/Em5C8hPHcnUsEaCe39pGvQ
