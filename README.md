# ANX Network Bridge for NeoForge

English · [Русский](README_RU.md)

The official [anx.run](https://anx.run) agent for NeoForge servers. It reports how many people play, serves temporary MOTD
verification codes, detects Floodgate players and can give out rewards for votes.

## Requirements

- NeoForge 21.1 or newer (Minecraft 1.21.1 and newer)
- Java 21, or Java 25 for Minecraft 26
- A dedicated server. Players do not need the mod.
- A pairing code from the network settings of your server on anx.run

Checked on real servers: NeoForge 21.1.268, 21.11.48, 26.3.0.119 and 26.4.1.5-beta.

## Install

1. Download `anx-network-bridge-neoforge-1.0.0.jar` from [Releases](https://github.com/CtrlAltBogdan/anx-network-bridge-neoforge/releases) or [anx.run/downloads](https://anx.run/downloads#neoforge).
2. Compare `sha256sum anx-network-bridge-neoforge-1.0.0.jar` with the checksum on that page.
3. Copy the jar to the `mods/` directory of the server and restart it.
4. Run `anx pair <code>` in the server console. The credential is written to `config/anx-network-bridge/agent.key`.
5. Review `config/anx-network-bridge/config.yml`. The whole server is one mode: map it with `[local]`.

Do not publish `agent.key`. Telemetry never contains player names, UUIDs, addresses or chat. Nicknames are received only for
vote rewards and are used in the commands that you write in `config.yml`.

## Commands

- `anx status` shows the connection, the queue and the last error.
- `anx pair <code>` pairs the server or replaces its key.

Both are open to whoever may run `/stop`.

When the API is unavailable, at most 10 recent measurements (no older than four minutes) are kept and sent later in order.

## Build and test

```sh
./gradlew clean build
```

Use JDK 25 to run the build. It compiles with warnings treated as errors, runs the core integration test, checks the core lock and
inspects the jar in `build/libs/`. The core version is recorded in `core.lock`; update it only with `scripts/update-core.sh vX.Y.Z`.

## Support and security

Report bugs through the support of [Anonix](https://anonix.cloud). Report vulnerabilities privately as described in [SECURITY.md](SECURITY.md).

## License

MIT. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md).
