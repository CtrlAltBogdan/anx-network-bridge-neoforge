# ANX Network Bridge for NeoForge

English · [Русский](README_RU.md)

The official [anx.run](https://anx.run) agent for NeoForge servers. It reports how many people play, serves temporary MOTD
verification codes, detects Floodgate players and can give out rewards for votes.

## Requirements

- NeoForge 21.1 or newer (Minecraft 1.21.1 and newer)
- Java 21, or Java 25 for Minecraft 26
- A dedicated server. Players do not need the mod.
- A pairing code from your server or network page on anx.run

Every build runs on real servers in GitHub Actions: NeoForge 21.1.268, 21.11.48, 26.3.0.119 and 26.4.1.5-beta.

## Install

1. Download `anx-network-bridge-neoforge-1.3.0.jar` from [Releases](https://github.com/CtrlAltBogdan/anx-network-bridge-neoforge/releases) or [anx.run/downloads](https://anx.run/downloads#neoforge).
2. Compare `sha256sum anx-network-bridge-neoforge-1.3.0.jar` with the checksum on that page.
3. Copy the jar to the `mods/` directory of the server and restart it.
4. Run `anx pair <code>` in the server console. The credential is written to `config/anx-network-bridge/identity.key`.
5. Review `config/anx-network-bridge/config.yml`. The whole server is one mode: map it with `[local]`. Then run `anx reload`.

To update from an older version, replace the jar and restart. The settings stay and the mod gets a key of its own by itself.

Do not publish `identity.key`: it is the private key of this installation. Nicknames are received only for
vote rewards and are used in the commands that you write in `config.yml`.

## Commands

- `anx status` shows the connection, the queue and the last error.
- `anx pair <code>` pairs the server or replaces its key.
- `anx reload` applies `config.yml` without a restart.
- `anx update` tells whether there is a newer version. It installs nothing.
- `anx rotate` changes the key of this installation, for example after a leaked backup.
- `/anxlink <code>` is for players: the own statistics in an account of anx.run.

They are open to whoever may run `/stop`.

## What is sent

| Part | What | Default |
|---|---|---|
| Counts | How many people play, by mode and server | on |
| `performance` | TPS, length of ticks, memory, processor, worlds, chunks, entities, the list of mods. Only you and your team see it on anx.run | on |
| `players` | Names, ids, skins, the time of joining and leaving | off, also has to be switched on on anx.run |

Never sent: passwords, tokens, settings files, chat, commands, positions, inventories, IP addresses of players, variables of the
environment and private keys. If you switch `players` on, tell your players: [anx.run/guides/players-privacy](https://anx.run/guides/players-privacy).

Every message is signed with the key of this installation. A signature shows who has sent a message and that nobody has changed it. It
does not prove that the numbers are true: the server belongs to its owner, so anx.run compares them with its own checks.

## Confirm ownership

anx.run asks you to prove that an address is yours. After `anx pair <code>` the mod adds a short code to the description in the server
list; anx.run sees it there, and the mod removes it again. A code from the page of a single server gives the mod a key for this check
only: it sends no measurements and expires about a day after the check. To send statistics, pair with a code from the network settings.

When the API is unavailable, at most 10 recent measurements (no older than four minutes) are kept and sent later in order.

## Language of the messages

The mod writes to the console and answers players in Russian or in English. The owner chooses: `anx.language: ru` or `anx.language: en` in
`config.yml`, then `anx reload`. Without that line it is Russian.

Every setting in `config.yml` is described in both languages. An existing file is never changed, so after an update the complete sample with
its descriptions lies next to it: `config.example.yml`.

A console that cannot show Cyrillic letters gets English, players are still answered in the chosen language. To see Russian in the console,
start Java with `-Dstdout.encoding=UTF-8` or set `LANG=C.UTF-8`.

## Build and test

```sh
./gradlew clean build
scripts/server-test.py neoforge 21.1.268 build/libs/anx-network-bridge-neoforge-1.3.0.jar
```

Use JDK 25 to run the build. It compiles with warnings treated as errors, runs the core integration test, checks the core lock and
inspects the jar in `build/libs/`. The core version is recorded in `core.lock`; update it only with `scripts/update-core.sh vX.Y.Z`.

## Support and security

Use GitHub Issues for reproducible bugs. Report vulnerabilities privately as described in [SECURITY.md](SECURITY.md).

## License

MIT. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md).
