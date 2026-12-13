# NTS Launcher

Independent Java application launcher and read-only JAR security toolkit / 独立 Java 应用启动与静态审计工具.

## Run the release

Install Java 21 and download the single JAR from Releases.

```sh
java -jar nts-launcher-0.1.0.jar
```

The same file includes JavaFX for Windows x64, Linux x64 and macOS Intel/Apple Silicon. Native Windows and Linux ARM64 are not included.

## Build from source

Requirements: JDK 21, Maven 3.9+, graphical desktop.

```sh
mvn clean install
mvn -pl nts-app javafx:run
```

## Usage / 使用方法

1. Obtain Java and the target JAR from their official publishers. Select absolute paths.
2. Enter SHA-256 hashes obtained independently from a trusted source. A self-computed hash alone does not authenticate a publisher.
3. Configure the heap and garbage collector, and explicitly launch the application. Stop and view process output in the UI.
4. Use the Audit tab to inspect a selected JAR without executing or extracting it. Observations are heuristic and not a malware verdict.
5. Save or load the JSON profile at `~/.nts-launcher/profile.json`. Do not trust profiles from unverified sources.

Supports legitimately obtained Java applications including Burp Suite Community and licensed Professional editions. No third-party binaries, licensing changes or agent injection are provided.

## Status

0.1.0 is an initial preview, not a production release. CI verifies Linux; the release checks all embedded platform archives and the Linux runtime classpath. Full graphical runtime tests on each platform are pending. See [architecture](docs/architecture.md), [security](SECURITY.md) and [changelog](CHANGELOG.md) for limitations and planned work. No native installer, publisher signature validation, automatic updates or full localization yet.
