# NTS Launcher

Local Java application manager and read-only JAR inspection tool.

## Run
Install Java 21 or newer and run the single JAR from Releases:
```sh
java -jar nts-launcher-0.2.0.jar
```
Version 0.2.0 is a Swing + FlatLaf preview. To build from source:
```sh
mvn -Prelease-jar clean verify
java -jar nts-app/target/nts-app-0.2.0-all.jar
```

## Workflow
Discover installed JDKs and select a runnable JAR, or discover applications in a chosen folder. First launch or changed files require explicit confirmation of the local SHA-256 baseline. Strict mode requires separately trusted hashes. No automatic execution of discovered applications. Configuration is saved locally and restored on launch. Use Advanced for JVM options and hashes, and Static analysis for bounded class/method/field/package inventory.

Local hashes detect changes; they do not authenticate publishers. JDK release metadata and the main class version provide preliminary compatibility checks, not full application compatibility. The launcher supports ordinary Java applications; no licensing changes or bytecode modification.

See [architecture](docs/architecture.md), [automation](docs/automation.md), [security](SECURITY.md) and [changelog](CHANGELOG.md).
