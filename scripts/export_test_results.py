"""Export portable test evidence without Maven's machine paths/environment fields."""
import json
from pathlib import Path
from xml.etree import ElementTree

root = Path(__file__).resolve().parents[1]
suites = []
for path in sorted((root / "target/surefire-reports").glob("TEST-*.xml")):
    tree = ElementTree.parse(path).getroot()
    cases = []
    for case in tree.findall("testcase"):
        outcome = "failed" if case.find("failure") is not None else "error" if case.find("error") is not None else "skipped" if case.find("skipped") is not None else "passed"
        cases.append({"name": case.get("name"), "seconds": float(case.get("time", 0)), "result": outcome})
    suites.append({"suite": tree.get("name"), "tests": int(tree.get("tests", 0)), "failures": int(tree.get("failures", 0)), "errors": int(tree.get("errors", 0)), "skipped": int(tree.get("skipped", 0)), "seconds": float(tree.get("time", 0)), "cases": cases})
if not suites:
    raise SystemExit("No test report found. Run mvnw test first.")
(root / "docs/integration-test-results.json").write_text(json.dumps({"source": "Maven Surefire XML reports", "suites": suites}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print("Exported", sum(x["tests"] for x in suites), "test cases")
