# Architecture

- nts-core: runtime and bounded folder discovery, executable JAR metadata, local workspace persistence, explicit integrity confirmation, process construction and read-only ASM structural inventory.
- nts-app: Swing / FlatLaf UI; EDT-only updates; background tasks; independent process waiting and log draining; bounded displayed logs.
- Draft profiles do not require hashes. Standard launches require explicit local baseline approval on first use or modification; strict verification requires matching trusted hashes. Actual launch rechecks pinned hashes. TOCTOU and compromised JDK dependencies remain outside the threat model.
- Discovery inspects JDK release metadata without executing discovered binaries. Compatibility uses the manifest main class header as a lower bound, not a comprehensive runtime requirement.
- Workspace is local JSON, limited and atomically saved; existing legacy profile may be imported. A validated previous configuration is kept as backup, and explicit recovery preserves the corrupted original. Logs are memory-only, scoped to the process and visibly report discarded chunks. PID, uptime and cumulative CPU duration are displayed when available. Closing the launcher asks before stopping a running child. Stop escalates after five seconds.
- Static analysis does not load or rewrite target classes. ASM counts structure with bounded archive reads. Findings are not malware or publisher verdicts.

Remaining: complete localized diagnostics, official vendor version APIs, signed downloads, detached process mode, process resource metrics, deeper dependency/call graph analysis and graphical acceptance tests on all supported systems.
