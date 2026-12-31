#!/usr/bin/env python3
"""Lifecycle report: is anything this lab depends on losing support?

Reads the lifecycle table in TOOLS.md (between <!-- lifecycle:begin --> and <!-- lifecycle:end -->). Each
component lists one or more sources:

  eol:<product>/<cycle>   endoflife.date, e.g. eol:centos-stream/9   (end-of-support date for that cycle)
  github:<owner>/<repo>   GitHub: an archived repository gets no more fixes
  brew:<formula>          Homebrew: deprecated, disabled, or removed (Homebrew dropped tflint this way)
  date:<YYYY-MM-DD>       an end-of-support date written by hand, for products no service tracks

It reports lifecycle status only, never "a newer version exists":
  ok       supported, no end date within the warning window
  warn     support ends within --warn-days (default 180), or Homebrew deprecated it
  eol      support has ended, the repository is archived, or Homebrew disabled or removed it
  unknown  the source could not be read (network, rate limit); reported, never fails the run

Exit status: 1 if any component is eol, else 0. --status-file writes the worst status (ok, warn, eol);
the monthly lifecycle workflow uses it to decide whether its issue stays open.
Standard library only. Set GITHUB_TOKEN to avoid GitHub's 60-requests-an-hour anonymous limit.
"""

import argparse
import datetime as dt
import json
import os
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path

TOOLS_MD = Path(__file__).resolve().parent.parent / "TOOLS.md"
RANK = {"ok": 0, "unknown": 1, "warn": 2, "eol": 3}
USER_AGENT = "zoo-lab-lifecycle-report"


def rows(path):
    """(component, [sources], note) for each row of the lifecycle table."""
    text = path.read_text()
    block = re.search(r"<!-- lifecycle:begin -->(.*?)<!-- lifecycle:end -->", text, re.S)
    if not block:
        sys.exit(f"no lifecycle table in {path}")
    for line in block.group(1).splitlines():
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) < 2 or not cells[1].startswith("`"):
            continue  # header, separator, or blank
        sources = re.findall(r"`([^`]+)`", cells[1])
        yield cells[0].replace("`", ""), sources, cells[2] if len(cells) > 2 else ""


def fetch(url):
    """Parsed JSON, or None for 404 (the thing doesn't exist). Raises on other failures."""
    headers = {"User-Agent": USER_AGENT, "Accept": "application/json"}
    token = os.environ.get("GITHUB_TOKEN")
    if token and url.startswith("https://api.github.com/"):
        headers["Authorization"] = f"Bearer {token}"
    try:
        with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=15) as resp:
            return json.load(resp)
    except urllib.error.HTTPError as err:
        if err.code == 404:
            return None
        raise


def by_date(end, today, warn_days, what):
    """Status for an end-of-support date (a 'YYYY-MM-DD' string, True = already ended, False = none set)."""
    if end is True:
        return "eol", f"{what}: support has ended"
    if not end:
        return "ok", f"{what}: no end of support announced"
    days = (dt.date.fromisoformat(end) - today).days
    if days < 0:
        return "eol", f"{what}: support ended {end}"
    if days <= warn_days:
        return "warn", f"{what}: support ends {end} ({days} days)"
    return "ok", f"{what}: supported until {end}"


def check(source, today, warn_days):
    kind, _, arg = source.partition(":")
    if kind == "eol":
        product, _, cycle = arg.partition("/")
        data = fetch(f"https://endoflife.date/api/{product}/{cycle}.json")
        if data is None:
            return "unknown", f"endoflife.date has no {product} {cycle}"
        return by_date(data.get("eol"), today, warn_days, f"{product} {cycle}")
    if kind == "github":
        data = fetch(f"https://api.github.com/repos/{arg}")
        if data is None:
            return "eol", f"github {arg}: repository gone"
        if data.get("archived"):
            return "eol", f"github {arg}: archived (no more fixes)"
        return "ok", f"github {arg}: active"
    if kind == "brew":
        data = fetch(f"https://formulae.brew.sh/api/formula/{arg}.json")
        if data is None:
            return "eol", f"brew {arg}: no longer in Homebrew"
        if data.get("disabled"):
            return "eol", f"brew {arg}: disabled ({data.get('disable_reason') or 'no reason given'})"
        if data.get("deprecated"):
            return "warn", f"brew {arg}: deprecated ({data.get('deprecation_reason') or 'no reason given'})"
        return "ok", f"brew {arg}: available"
    if kind == "date":
        return by_date(arg, today, warn_days, "listed end of support")
    return "unknown", f"unknown source type {source!r}"


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--warn-days", type=int, default=180, help="warn this many days before support ends")
    ap.add_argument("--markdown", action="store_true", help="print a Markdown table (for the GitHub issue)")
    ap.add_argument("--status-file", help="write the worst status (ok, warn or eol) to this file")
    ap.add_argument("--today", type=dt.date.fromisoformat, default=dt.date.today(), help=argparse.SUPPRESS)
    args = ap.parse_args()

    results = []
    for component, sources, note in rows(TOOLS_MD):
        findings = []
        for source in sources:
            try:
                findings.append(check(source, args.today, args.warn_days))
            except Exception as err:  # network, rate limit, bad JSON: report, don't fail the run
                findings.append(("unknown", f"{source}: could not check ({err})"))
        status = max((s for s, _ in findings), key=RANK.get)
        results.append((component, status, findings, note))

    worst = max((r[1] for r in results), key=RANK.get, default="ok")
    worst = "ok" if worst == "unknown" else worst

    if args.markdown:
        print(f"Lifecycle report for {args.today} (warning window: {args.warn_days} days).\n")
        print("| Status | Component | Details |\n|---|---|---|")
        for component, status, findings, note in sorted(results, key=lambda r: -RANK[r[1]]):
            details = "<br>".join(d for _, d in findings) + (f"<br>*{note}*" if note else "")
            print(f"| **{status}** | {component} | {details} |")
        print("\nGenerated by `make eol` (apps/zoo/scripts/eol.py) from the lifecycle table in apps/zoo/TOOLS.md.")
    else:
        colour = {"ok": "32", "warn": "33", "eol": "31", "unknown": "90"}
        print(f"lifecycle (TOOLS.md, warning window {args.warn_days} days)")
        for component, status, findings, _ in results:
            print(f"  \033[{colour[status]}m{status:<7}\033[0m {component}")
            for s, detail in findings:
                if s != "ok" or status == "ok":
                    print(f"            {detail}")

    if args.status_file:
        Path(args.status_file).write_text(worst + "\n")
    return 1 if worst == "eol" else 0


if __name__ == "__main__":
    sys.exit(main())
