"""Calculate classification and coverage statistics from the local benchmark."""
import csv
import statistics
import sys
from collections import Counter
from pathlib import Path

root = Path(sys.argv[1] if len(sys.argv) > 1 else "target/evaluation")
with (root / "predictions.csv").open(encoding="utf-8") as stream:
    rows = list(csv.DictReader(stream))
if not rows:
    raise SystemExit("No measurements")
with Path(__file__).with_name("labels.csv").open(encoding="utf-8") as stream:
    labels = {r["method"]: r for r in csv.DictReader(stream)}
if len(rows) != len(labels) or {r["method"] for r in rows} != labels.keys():
    raise SystemExit("Incomplete or duplicate predictions. Finish the sweep before scoring.")

if root.name == "evaluation-full":
    with (root / "evidence.csv").open("w", newline="") as output:
        writer = csv.writer(output)
        writer.writerow(["method", "distribution", "timing", "branches", "allocation", "library_dominated"])
        for row in rows:
            with (root / (row["method"] + ".csv")).open(encoding="utf-8") as raw:
                lines = raw.readlines()
            meta = dict(line[2:].strip().split("=", 1) for line in lines if line.startswith("# "))
            samples = list(csv.DictReader(line for line in lines if not line.startswith("# ")))
            modes = {"TIMING", "MEMORY", "HEAP", "COUNTS"}
            sizes = {sample["size"] for sample in samples}
            observed = {(sample["size"], sample["mode"]) for sample in samples}
            if len(sizes) != 6 or observed != {(n, mode) for n in sizes for mode in modes} or len(samples) != 24:
                raise SystemExit("Missing or duplicate worker results for " + row["method"])
            if any(len(s["samples"].split(";")) != int(meta["repetitions"]) for s in samples):
                raise SystemExit("Incomplete trials for " + row["method"])
            dominated = any("dominated=true" in v for k, v in meta.items() if k.startswith("library_"))
            writer.writerow([row["method"], meta["distribution"], meta["timing_fit"],
                             meta["back_edges_fit"], meta["allocation_fit"], dominated])

with (root / "confidence.csv").open("w", newline="") as output:
    writer = csv.writer(output)
    writer.writerow(["confidence", "methods", "exact", "no_estimate", "exact_fraction"])
    for level in ("STRONG EVIDENCE", "MODERATE EVIDENCE", "LOW CONFIDENCE", "INCONCLUSIVE"):
        group = [r for r in rows if r["confidence"] == level]
        right = sum(r["hybrid"] == r["expected"] for r in group)
        missing = sum(r["hybrid"] == "INCONCLUSIVE" for r in group)
        writer.writerow([level, len(group), right, missing, right / len(group) if group else ""])

with (root / "metrics.csv").open("w", newline="") as output, \
        (root / "confusion.csv").open("w", newline="") as matrix:
    metrics = csv.writer(output)
    confusion = csv.writer(matrix)
    metrics.writerow(["split", "signal", "label", "precision", "recall"])
    confusion.writerow(["split", "signal", "expected", "predicted", "count"])
    for split in ["all", *sorted({r["split"] for r in rows})]:
        data = [r for r in rows if split == "all" or r["split"] == split]
        print(split, len(data), "methods")
        for key in ("static", "empirical", "hybrid"):
            counts = Counter((r["expected"], r[key]) for r in data)
            for (truth, prediction), count in sorted(counts.items()):
                confusion.writerow([split, key, truth, prediction, count])
            for label in sorted({r["expected"] for r in data}):
                tp = counts[label, label]
                positives = sum(r[key] == label for r in data)
                actual = sum(r["expected"] == label for r in data)
                metrics.writerow([split, key, label, tp / positives if positives else "", tp / actual])
            correct = sum(r["expected"] == r[key] for r in data)
            missing = sum(r[key] in ("UNKNOWN", "INCONCLUSIVE") for r in data)
            print(f"  {key}: {correct}/{len(data)} exact, {missing} abstentions")
        for level in sorted({r["confidence"] for r in data}):
            group = [r for r in data if r["confidence"] == level]
            right = sum(r["hybrid"] == r["expected"] for r in group)
            print(f"  {level}: {right}/{len(group)} exact")
        expected = [r for r in data if r["expected_abstention"] == "true"]
        print("  Intended static abstentions:", sum(r["static"] == "UNKNOWN" for r in expected), "of", len(expected))
        for key in ("static_ns", "profile_ns"):
            median = statistics.median(int(r[key]) for r in data)
            print(f"  {key} median {median / 1e6:.3f} ms")
