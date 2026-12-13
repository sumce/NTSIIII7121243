# NTS Launcher v0.2.0 — Preview

## Highlights
- Redesigned desktop workbench using Swing and FlatLaf, with light/dark themes and Chinese/English navigation.
- Discover local Java runtimes and executable JARs; inspect JDK metadata and main-class compatibility.
- Multiple local application profiles, automatic save and restore, and migration of the previous saved profile when available.
- Calculate SHA-256 automatically; confirm a local integrity baseline on first launch or file changes. Strict mode supports independently trusted hashes.
- Preview command arguments, manage the child process independently of its logs, and stop with a timeout.
- Bounded read-only ASM inventory of classes, methods, fields and packages.
- Single shaded executable JAR, SHA-256 checksum and CycloneDX SBOM.

## Run
Java 21 or newer and a graphical desktop are required.

```sh
java -jar nts-launcher-0.2.0.jar
```

## Limitations
Unsigned preview. Cross-platform GUI acceptance testing, full localization, publisher signature verification, official online version checks and resource metrics are not complete. Local hash baselines are not publisher authentication. No automatic execution of discovered files.
