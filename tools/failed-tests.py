#!/usr/bin/env python3
"""Prints the failed instrumentation tests in a results folder as Class#method, comma separated.

    tools/failed-tests.py <results folder> [--skip NAME] [--only NAME]

--skip leaves out tests whose class name contains NAME, --only keeps just those. Exits 0 whatever it
finds; an empty line means no failed test (or none that were asked for).
"""
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def failed(folder: Path):
    for report in sorted(folder.rglob("TEST-*.xml")):
        for case in ET.parse(report).getroot().iter("testcase"):
            if case.find("failure") is not None or case.find("error") is not None:
                yield case.get("classname", ""), case.get("name", "").split("[")[0]


def main(argv):
    folder, skip, only = Path(argv[1]), None, None
    if "--skip" in argv:
        skip = argv[argv.index("--skip") + 1]
    if "--only" in argv:
        only = argv[argv.index("--only") + 1]
    chosen = {
        f"{cls}#{name}"
        for cls, name in failed(folder)
        if (skip is None or skip not in cls) and (only is None or only in cls)
    }
    print(",".join(sorted(chosen)))


if __name__ == "__main__":
    main(sys.argv)
