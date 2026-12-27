#!/usr/bin/env python3
"""Turn the Android emulator test results into a summary that names the flow that broke.

A red build nobody can read is a red build people learn to ignore (PW-063), so the
job summary lists each flow by name, whether it passed, and the assertion message for
anything that failed.
"""
import glob
import os
import sys
import xml.etree.ElementTree as ET

FLOWS = {
    "sidebarHidesAndComesBack": "Hide the sidebar and get it back",
    "reopeningABookLandsOnTheLastPageReadElsewhere": "Reopen a book where it was left",
    "selectingTextShowsTheColourBarAndADraggedHandleResizesIt": "Select text, then drag a selection handle",
    "theSystemOffersPagewiseForAPdfAndNotForOtherFiles": "Pagewise in the Open with menu",
    "openingAPdfFromAnotherAppLandsInTheReader": "Open a PDF handed over by another app",
    "aSecondDocumentOpensInTheAppThatIsAlreadyRunning": "Open a second PDF in the running app",
    "aFileThatIsNotAPdfSaysSo": "Say so when the file is not a PDF",
}

RESULT_GLOBS = [
    "composeApp/build/outputs/androidTest-results/connected/**/*.xml",
    "composeApp/build/outputs/androidTest-results/connected/*.xml",
    "composeApp/build/outputs/androidTest-results/**/*.xml",
]


def find_results():
    seen = []
    for pattern in RESULT_GLOBS:
        for path in glob.glob(pattern, recursive=True):
            if path not in seen:
                seen.append(path)
    return seen


def main() -> int:
    paths = find_results()
    if not paths:
        lines = [
            "## Android flows: no test results",
            "",
            "The instrumented run produced no result files, so nothing can be said about the "
            "three flows. That usually means the emulator or the APK failed before any test ran; "
            "read the job log above.",
        ]
        print("\n".join(lines))
        write_summary(lines)
        return 0

    rows = []
    failures = 0
    for path in paths:
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError as exc:
            rows.append(("(unreadable results)", "failed", f"{os.path.basename(path)}: {exc}"))
            failures += 1
            continue
        for case in root.iter("testcase"):
            name = (case.get("name") or "").split("[")[0]
            label = FLOWS.get(name, name)
            failure = case.find("failure")
            skipped = case.find("skipped")
            if failure is not None:
                failures += 1
                message = (failure.get("message") or failure.text or "").strip().split("\n")[0]
                rows.append((label, "FAILED", message[:300]))
            elif skipped is not None:
                rows.append((label, "skipped", (skipped.get("message") or "")[:200]))
            else:
                rows.append((label, "passed", ""))

    lines = ["## Android flows on the emulator", ""]
    if failures:
        lines.append(f"**{failures} flow(s) failed.** Each one names the flow and the assertion that broke.")
    else:
        lines.append("All three flows passed on the emulator.")
    lines.append("")
    lines.append("| Flow | Result | What broke |")
    lines.append("| --- | --- | --- |")
    for label, result, message in rows:
        lines.append(f"| {label} | {result} | {message or ''} |")

    text = "\n".join(lines)
    print(text)
    write_summary(lines)
    return 0


def write_summary(lines):
    target = os.environ.get("GITHUB_STEP_SUMMARY")
    if not target:
        return
    with open(target, "a", encoding="utf-8") as handle:
        handle.write("\n".join(lines) + "\n")


if __name__ == "__main__":
    sys.exit(main())
