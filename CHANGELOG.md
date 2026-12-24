# Changelog

This project follows [Semantic Versioning](https://semver.org). Tags are never moved.

## [1.1.0] - 2026-12-24

Made for anx.run 2.2.0. `config.yml` and `agent.key` of 1.0.0 keep working; replace the jar and restart.

### Added
- `anx reload` applies `config.yml` without a restart.
- Keys that only confirm ownership of a server (anx.run 2.2.0): the code is shown in the server list, no measurements are sent, and
  the key file is removed when the key expires.
- A mode in `config.yml` that names an unknown server is reported in the log.

### Fixed
- Pairing again after a revoked key no longer sends old measurements with the new key, which could stop it at once.
- A firewall or rate-limit page between the server and anx.run is retried instead of being taken for a revoked key.
- A mode whose servers do not exist is reported as unknown, not as offline.
- New ownership codes are picked up within a minute, not five, during the first 15 minutes after pairing, a restart or a reload.
- `agent.key` is written in one step and is readable only by its owner from the start.

### Security
- Spaces in a voter's nickname become `_` before it is put into a reward command, so a nickname cannot add arguments to it.

### Changed
- The code in the server list appears and disappears at once instead of with the next measurement.
- A new `config.yml` has no sample modes. The sample `lobby: [lobby]` of 1.0.0 is ignored, and a single mode means the whole server.
- Every build and release is tested on real NeoForge servers. Gradle 9.9.4, current GitHub Actions.

## [1.0.0] - 2026-12-24

First version for NeoForge, published on anx.run only.

### Added
- Pairing, heartbeat, player counts, MOTD verification and diagnostics.
- Optional Geyser/Floodgate accounting and vote rewards run by the commands of the owner.
- Bounded ordered retry queue and permanent stop after a key is refused.
