# Automation

Only two active workflow files are maintained. Development commits go directly to main.

| Workflow | Trigger | Outputs |
|---|---|---|
| CI | main push or manual | Linux Maven verification, OSV API check of Maven-resolved dependencies and short-lived test reports |
| Release packages | push of a v* tag or manual | Windows, Linux and macOS app images, platform-specific aggregate CycloneDX SBOMs, SHA-256 checksum files |

Ordinary commits do not trigger packaging or SBOM generation. There are no scheduled jobs or automated pull requests. CI cancels superseded runs for the same ref. Cross-platform verification is performed by the release workflow; the normal CI uses Linux to reduce runner use.

To build on demand, open Actions > Release packages > Run workflow. Alternatively push a version tag, for example v0.5.1. Outputs are available in that run's artifacts. A manual dispatch can optionally request publication of a preview after all three packaging jobs pass. The explicit v0.1.0 release-request commit dispatches this workflow once after CI passes; ordinary commits never dispatch it.

Packages are unsigned application images, not native installers. SHA-256 is transfer-integrity verification, not publisher authentication. Review CI and release results before distributing.

For macOS only, a pre-1.0 project version `0.x.y` maps to bundle version `1.x.y` to satisfy jpackage. The Maven artifact version and GitHub release tag are unchanged.
