# SpaceMiner, Kotlin 2027: ground rules

These hold for every change on this branch. If a request seems to break one, stop and ask.

## 1. The server is the game

- Every world is playable from start to finish with server-side code alone: the map, every move, turn,
  Grabbot, rewrite, wormhole, score, release check and win or loss.
- A scenario plays a whole mission with no view attached. If a rule can only be seen working in a browser,
  it is in the wrong place.
- The game core is plain Kotlin under `kotlin/`. It imports no web, HTTP, Minecraft or UI type.

## 2. Views only show it

- The web page, a future Minecraft world, a terminal or a read-aloud version are views. They show the
  state the server sends and pass the player's acts back. None of them holds a game rule, a score or a
  decision.
- A new view never needs a change to the rules. A rule change never needs a change to a view's logic.

## 3. Built on HEART, RISE and ARTIE

- The game is a HEART service (Hypermedia Enforced Agentic Reliable Transactions; see the
  heart-rise-artie repo: `heart/ARCHITECTURE.md`, `spec/SPEC.md`). Each response carries the game state
  and the acts allowed next. An act that is absent is not allowed: a ship facing rock has no "go" that
  way, and a Cadet has no act a Cadet has not unlocked. The server enforces this; a view does not.
- Views are representations of those resources, chosen by negotiation, not separate APIs.
- Players' programs and agents drive the game the way ARTIE drives any HEART service: by following the
  acts offered, never by calling hidden endpoints. Any HEART client can play, and
  `client/artie-minecraft` is the route to a Minecraft view.
- Use the heart-rise-artie libraries; do not write another hypermedia layer here.

### The shape, from the Nov 27 2026 spike ("One world, three screens")

The spike (`~/repos/spaceminer`, branch `spike/prototype`, not on GitHub, no tests) found the shape. This
branch is the clean-room redo of it, scenario by scenario. Keep the shape:

- **A declaration, not a controller.** The server declares a world to the HEART library once
  (`ResourceType`: collection, `sm:` profile, acts with input classes, `Offers` keyed by phase,
  `StateView`, `Finding`) and hands it over as a `HeartResource` (load, perform, find, past). No routes,
  no controllers, no JSON mapping of our own. The library serves HTML, HAL Schema Forms, HAL-FORMS, JSON,
  ETags, history, `?asOf=`, auth and every refusal (428, 412, 409 with `whyAbsent`, 422).
- **Offers depend on one key.** A world's phase (`DEVELOPMENT`, `RELEASED`) alone decides its forms, so
  the sets can be hashed and cached. A rule the schema cannot say is a 422 `rule-refused` naming the field.
- **Event-sourced.** A world is one stream in heart-eventsourcing (Postgres, or memory for tests). Each
  act becomes one event (`WorldActs`); state is the fold (`WorldProjector`), never stored as the truth.
- **The rules are one pure function.** `Game.play(board, moves)` runs in the fold, on the server, so
  every view animates the same `steps` and `outcome` and no two screens can disagree about who won.
- **Kids' code only produces moves.** In the browser it runs sandboxed (a Worker with no fetch, killed
  after a second) and sends `sm:run-program {author, moves, code}`. The server decides what happened.
  The Kotlin DSL follows the same rule: a program yields moves; the server plays them.
- **Views follow the forms.** The browser (canvas + heart-ts, one act at a time so each carries the
  newest ETag) shows paint tools only while `sm:place-cell` is offered. Minecraft is a Paper plugin that
  drives ARTIE (`ArtieClient`), never raw HTTP, with block work behind a `BlockWorld` interface so it runs
  without Paper. Block looks come from `/palette`.
- **heart-rise-artie as an included build** (`includeBuild` of the checkout next to this repo), changed
  in no line by Space Miner. The HEART TCK runs against the world resource, as the tickets domain does.

The spike's own notes list what comes after: Dojos and accounts, PULSE for live viewers, QUERY
snapshots, the release pipeline, sync and heart-grid. The spike planned a new repo,
`JogoShugh/spaceminer-heart`; this work is in SpaceMiner on `spaceminer-kotlin-2027` instead, unless the
author says otherwise.

## 4. Gherkin first

- bdd-gates (kotlin-stack-v2) is installed. A scenario comes first, is seen red, then the code makes it
  green. If a gate blocks you, satisfy it; never work around it. The gate files are the author's.
- Scenarios say what a player or a mentor sees ("the Grabbot is rewritten and carries ore to the Harbor"),
  not how the code does it.

## 5. Space Miner's story

- You mine asteroids that threaten planets. You never mine planets.
- Rogue self-replicating robots (Grabbots) push the asteroids. Rewriting a Grabbot brings it into the
  Lantern Fleet, and it docks at the Harbor.
- Travel is a "wormhole" or a "hyperspace jump", never "link to".
- Code shown to players is JavaScript/TypeScript or Kotlin, never Python.
- Events are open to every ninja with their own project; Space Miner is the beginner option.

## 6. The old code

The Meteor 1.4 / Quintus code (`client/`, `lib/`, `server/`) stays as it is, as reference for maps,
sprites and lessons. New work goes in `kotlin/` and the HEART service around it.
