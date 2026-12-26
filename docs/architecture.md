# Architecture

`NeoForgeBridge` is the only game-facing class. NeoForge runs with the names of the game itself, so one build serves every version
from 21.1 on; the few calls that changed later are looked up at run time.

Game state is read on the server thread; HTTP, retries, configuration, MOTD proof state, Floodgate lookup and rewards belong to the
vendored core and run on its own thread. UUIDs are used only in memory to ask Floodgate who plays on Bedrock.

`core.lock` binds `core/src` to an immutable core tag, commit and source hash. Gradle and CI both reject a changed tree, so every
platform speaks the same protocol.

## Keys, players and performance (1.2.0)

`Identity` makes the Ed25519 pair, `Agent` signs every request with it: installation, method, path, SHA-256 of the body, time, sequence, run
and nonce. Pairing is a challenge: anx.run sends a random text, the plugin returns its signature. A token of an older version is exchanged for
a key without a new code.

`Players` turns joins, leaves and moves into numbered events with a checksum of the list. `Performance` adds one point a minute; `Ticks` is the
only part that runs on the game thread, it stores one number per tick. Both queues are bounded, so a long outage costs little memory.
