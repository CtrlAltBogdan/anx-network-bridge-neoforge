# Architecture

`NeoForgeBridge` is the only game-facing class. NeoForge runs with the names of the game itself, so one build serves every version
from 21.1 on; the few calls that changed later are looked up at run time.

Game state is read on the server thread; HTTP, retries, configuration, MOTD proof state, Floodgate lookup and rewards belong to the
vendored core and run on its own thread. UUIDs are used only in memory to ask Floodgate who plays on Bedrock.

`core.lock` binds `core/src` to an immutable core tag, commit and source hash. Gradle and CI both reject a changed tree, so every
platform speaks the same protocol.
