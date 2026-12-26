# Releasing

1. Update the core with `scripts/update-core.sh vX.Y.Z` if required, review the diff and run `./gradlew clean build`.
2. Set the same version in `gradle.properties` and `CHANGELOG.md`; it must match `Agent.VERSION` of the core.
3. Push `main`. When this version has no release yet, the Release workflow builds it, runs the jar on
   real servers (`scripts/server-test.py`), creates the tag `vX.Y.Z` and publishes the jar
   with its SHA-256.

Never move or reuse a released tag. If something is wrong, publish a new patch version.

## ANX Shield

Before publishing, the workflow describes the build (`scripts/release.py describe`, with `release.json` for the level, compatibility and changes)
and registers it on anx.run (`scripts/release.py register`). Without that anx.run neither offers nor activates the version. A version with a suffix such as `1.3.0-rc.1`
is published as a pre-release and is offered only to those who have asked for them.
