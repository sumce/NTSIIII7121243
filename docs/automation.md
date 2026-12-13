# Automation

Only two workflows are maintained. Development commits go directly to main.

| Workflow | Trigger | Outputs |
|---|---|---|
| CI | main push or manual | Linux Maven verification, OSV scan |
| Release JAR | v* tag or manual | One executable JAR, SHA-256 file and aggregate CycloneDX SBOM |

Normal CI does not build the fat JAR or generate the SBOM. The explicit v0.1.0 release-request commit dispatches Release JAR once after CI passes. A manual run without publish_version only builds artifacts. With a version input, or a matching pushed tag, it publishes a preview after validation. Existing releases are not overwritten.

The release build uses one Linux runner. JavaFX libraries for Windows x64, Linux x64 and macOS Intel/Apple Silicon are embedded separately, selected at runtime. JDK 21 is required; Linux also requires the system GUI libraries used by JavaFX. Native Windows and Linux ARM64 are not included.

All embedded platform archives are inspected, and the Linux runtime classpath is checked without opening a GUI. This is not a full GUI or cross-platform runtime test. The artifacts are unsigned.
