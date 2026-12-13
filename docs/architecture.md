# Architecture

Two Maven modules reduce early project complexity: nts-core contains immutable configuration, hashing, process creation, and read-only archive inspection; nts-app is the JavaFX presentation layer. Split further only when boundaries justify it.

The user selects an absolute Java executable and application JAR, provides expected hashes obtained from a trusted source, then explicitly launches. No shell, arbitrary JVM flags, agent injection, or licensing changes. A hash pin is not publisher authentication. Local concurrent file replacement (TOCTOU), compromised JDK dependencies, and inherited OS state remain outside the current threat model.

Configuration is a local JSON file replaced atomically; it is not authenticated. No automatic launch or remote download. Archive inspection uses bounded entry/class reads without extracting or loading classes; observations are heuristic, nested archives are not inspected, and signature presence is not signature validation.

UI work is asynchronous; process output is bounded in the displayed log. Output may contain sensitive information and is not persisted by default.

## Next work before 1.0
Runtime compatibility detection, multi-profile management, trusted update metadata, cryptographic signature verification, packaging/signing, dependency scanning and SBOM, complete i18n/accessibility, CPU/RAM metrics, UI and end-to-end tests.
