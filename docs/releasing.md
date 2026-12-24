# Releasing

1. Update the core with `scripts/update-core.sh vX.Y.Z` if required, review the diff and run `./gradlew clean build`.
2. Set the same version in `gradle.properties` and `CHANGELOG.md`; it must match `Agent.VERSION` of the core.
3. Push `main`. When this version has no release yet, the Release workflow builds it, runs the jar on
   real servers (`scripts/server-test.py`), creates the tag `vX.Y.Z` and publishes the jar
   with its SHA-256.

Never move or reuse a released tag. If something is wrong, publish a new patch version.
