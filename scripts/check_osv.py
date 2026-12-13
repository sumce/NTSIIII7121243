"""Check Maven-resolved dependency coordinates against the public OSV API."""
import json
from pathlib import Path
import sys
import urllib.request

packages = set()
def visit(node, root=False):
    if not root:
        group, artifact, version = (node[k] for k in ("groupId", "artifactId", "version"))
        if group != "io.github.sumce.nts":
            packages.add((f"{group}:{artifact}", version))
    for child in node.get("children", []):
        visit(child)

for module in ("nts-core", "nts-app"):
    path = Path(module) / "target/dependency-tree.json"
    visit(json.loads(path.read_text(encoding="utf-8")), root=True)
if not packages:
    raise SystemExit("No external dependencies resolved; refusing an empty scan")

coords = sorted(packages)
report = []
for offset in range(0, len(coords), 100):
    batch = coords[offset:offset+100]
    queries = [{"package": {"ecosystem": "Maven", "name": name}, "version": version}
               for name, version in batch]
    req = urllib.request.Request("https://api.osv.dev/v1/querybatch",
          data=json.dumps({"queries": queries}).encode(),
          headers={"Content-Type": "application/json"}, method="POST")
    with urllib.request.urlopen(req, timeout=60) as response:
        data = json.load(response)
    results = data["results"]
    if len(results) != len(batch):
        raise RuntimeError("OSV returned an incomplete response")
    for (name, version), result in zip(batch, results):
        if result.get("next_page_token"):
            raise RuntimeError("OSV returned paginated findings; manual review required")
        report.append({"name": name, "version": version,
                       "vulnerabilities": result.get("vulns", [])})
out = Path("reports/osv.json")
out.parent.mkdir(exist_ok=True)
out.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
findings = [x for x in report if x["vulnerabilities"]]
print(f"Scanned {len(report)} Maven coordinates; {len(findings)} affected coordinates.")
for item in findings:
    print(item["name"], item["version"], ", ".join(v["id"] for v in item["vulnerabilities"]))
sys.exit(bool(findings))
