"""Assert that the suites for the checked-out features actually ran in verify."""
from pathlib import Path
from xml.etree import ElementTree

src = Path("backend/src")
code = src / "main/java/edu/campus/lostfound"
reports = Path("backend/target/surefire-reports")
expected = {"ApplicationTest"}
if any((src / "main/resources/db/migration").glob("V*.sql")):
    expected.add("MigrationTest")
if (code / "identity/Security.java").exists():
    expected.add("identity.ScopeTest")
if (code / "identity/EvidenceAccess.java").exists():
    expected.add("EvidenceAccessTest")
if (code / "identity/EvidenceFiles.java").exists():
    expected.add("identity.EvidenceTest")
if (src / "test/java/edu/campus/lostfound/CampusAuthenticationTest.java").exists():
    expected.add("CampusAuthenticationTest")

for suite in sorted(expected):
    report = reports / f"TEST-edu.campus.lostfound.{suite}.xml"
    if not report.is_file():
        raise SystemExit(f"Missing suite result: {report}")
    stats = ElementTree.parse(report).getroot().attrib
    if int(stats["tests"]) == 0 or any(int(stats[key]) for key in ("skipped", "errors", "failures")):
        raise SystemExit(f"Incomplete or failing suite: {suite}")
    print(f"{suite}: {stats['tests']} passed")

coverage = Path("backend/target/site/jacoco/jacoco.xml")
if not coverage.is_file():
    raise SystemExit(f"Missing JaCoCo report: {coverage}")
lines = ElementTree.parse(coverage).find("./counter[@type='LINE']")
if lines is None:
    raise SystemExit("Missing JaCoCo line counts")
covered, missed = int(lines.get("covered")), int(lines.get("missed"))
print(f"Overall lines covered: {covered}/{covered + missed} (informational)")
