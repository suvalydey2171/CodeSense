"""Check that an isolated sweep and its paired distribution runs are complete."""
import csv
from collections import Counter
from pathlib import Path
import sys

root = Path(sys.argv[1] if len(sys.argv) > 1 else "target/evaluation-full")


def read(name):
    with (root / name).open(encoding="utf-8", newline="") as stream:
        return list(csv.DictReader(stream))


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def by_method(name):
    rows = read(name)
    index = {row["method"]: row for row in rows}
    require(len(rows) == len(index), f"Duplicate method in {name}")
    return index


predictions = by_method("predictions.csv")
evidence = by_method("evidence.csv")
with Path(__file__).with_name("labels.csv").open(encoding="utf-8") as stream:
    labels = {row["method"]: row for row in csv.DictReader(stream)}
require(predictions.keys() == evidence.keys() == labels.keys(), "Method lists disagree")
families = {}
for name, row in predictions.items():
    family, split = row["family"], row["split"]
    require(families.setdefault(family, split) == split, f"Split leakage for {family}")
    require(row["expected"] == labels[name]["expected"], f"Wrong ground truth for {name}")
    require(row["empirical"] == evidence[name]["timing"], f"Timing mismatch for {name}")
    require(row["family"] == labels[name]["family_id"] and split == labels[name]["split"],
            f"Family or split mismatch for {name}")

timings = read("timings.csv")
require(Counter(r["method"] for r in timings) == Counter({n: 6 for n in labels}), "Missing timings")
require(len({(r["method"], r["size"]) for r in timings}) == len(timings), "Duplicate timing sizes")
pairs = read("distribution-check.csv")
eligible = set(families) - {"binary", "halve", "split", "mergeWork"}
require(Counter((r["family"], r["distribution"]) for r in pairs) ==
        Counter((f, d) for f in eligible for d in ("random", "sorted")), "Missing paired distributions")
methods = {}
for r in pairs:
    name = r["method"]
    require(methods.setdefault(r["family"], name) == name, "Paired methods differ")
    require(predictions[name]["family"] == r["family"] and predictions[name]["expected"] == r["expected"],
            f"Label mismatch for {name}")
    if r["distribution"] == "random":
        require(r["timing"] == evidence[name]["timing"] and r["branches"] == evidence[name]["branches"],
                f"Random baseline mismatch for {name}")

print(f"Verified {len(predictions)} methods, {len(families)} families and {len(pairs)} paired observations")
for level in ("STRONG EVIDENCE", "MODERATE EVIDENCE", "LOW CONFIDENCE", "INCONCLUSIVE"):
    group = [r for r in pairs if r["confidence"] == level]
    exact = sum(r["estimate"] == r["expected"] for r in group)
    print(f"{level}: {exact}/{len(group)} exact" if group else f"{level}: no observations")
