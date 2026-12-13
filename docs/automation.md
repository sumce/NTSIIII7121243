# Direct-to-main automation

Development commits can be pushed directly to main. No workflow creates pull requests, rewrites history, or automatically changes dependency versions.

| Workflow | Trigger | Outputs |
|---|---|---|
| Build and test | main pushes; existing feature/PR checks | Three-platform Maven verification and test reports |
| Dependency security | main pushes, daily at 03:17 UTC, manual | OSV vulnerability check; failure when vulnerabilities are reported |
| Dependency inventory | main pushes, Mondays at 04:23 UTC, manual | CycloneDX aggregate SBOM and dependency/plugin version reports |
| Desktop packages | main pushes, v* tags, manual | OS-specific jpackage app-image archives and SHA-256 checksums |

Artifacts are available under GitHub Actions. Packages are unsigned development builds, not native installers or automatically published releases. The SHA-256 file verifies transfer integrity, not publisher identity. Check the test and vulnerability results before distributing artifacts.

Direct commits are verified after they reach main; CI is not a pre-push enforcement mechanism. Failed runs must be investigated and fixed with a new commit. Scheduled workflows can be delayed by GitHub. No credentials or third-party application binaries are bundled.
