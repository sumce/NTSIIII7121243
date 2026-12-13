# Changelog

## 0.2.1-SNAPSHOT (unreleased)
- Validated configuration backup and explicit recovery; corrupt data is preserved.
- Strict mode requires re-entry of trusted hashes when enabled.
- Per-process bounded log queues, dropped-log notices, live PID, uptime and cumulative CPU time.
- Profile names refresh on save; obsolete one-time release dispatch removed.

## 0.2.0 (preview)
- Swing + FlatLaf workbench, one shaded JAR without JavaFX runtime extraction.
- Read-only Java/JAR discovery, draft profiles, automatic save/restore and first-use local integrity confirmation.
- Strict trusted hash mode, process lifecycle separated from output, stop timeout.
- Bounded ASM class/method/field/package inventory and additional core tests.
- Single executable JAR, SHA-256 and CycloneDX SBOM; releases require successful verification.

## 0.1.0 (initial preview)
- Java 21 / JavaFX desktop application with two themes and bilingual navigation.
- Explicit launch profile with hash checks, structured JVM options and managed process output.
- JSON configuration with atomic replacement.
- Bounded, read-only JAR metadata and API-reference audit.
- Core tests and Linux CI; one executable JAR with platform-specific JavaFX runtimes, SBOM and SHA-256 checksum.

Not a production release. Native installers, full localization, publisher verification and live version checks are not implemented.
