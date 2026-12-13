# Automation

Two workflows only: CI on main pushes or manual dispatch; Release JAR on version tags or manual dispatch. CI compiles, tests and scans resolved dependencies against OSV. Release builds one shaded Swing JAR on Linux, runs tests and headless verification, generates an aggregate SBOM and SHA-256 checksum. No JavaFX platform extraction or jpackage. Ordinary commits do not publish. Manual publication requires a version matching the POM, and existing releases are not overwritten. Current v0.2.0-SNAPSHOT is development only.
