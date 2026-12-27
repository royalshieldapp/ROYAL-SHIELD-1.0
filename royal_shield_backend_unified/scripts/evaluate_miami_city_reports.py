"""Run an isolated H3 Forecast pilot on City of Miami report-date observations."""

import argparse
from collections import Counter
from datetime import datetime, timezone
from hashlib import sha256
import json
from pathlib import Path
import ssl
from urllib.parse import urlencode
from urllib.request import urlopen

import h3

from services.forecast.models import ForecastObservation
from services.forecast.training import (
    FEATURE_SCHEMA,
    _metrics,
    build_temporal_samples,
    chronological_split,
    fit_xgboost_candidate,
)


SOURCE = (
    "https://services1.arcgis.com/CvuPhqcTQpZPT9qY/arcgis/rest/services/"
    "Crimes_public_67c0535145c14baf897e47a8d4986539/FeatureServer/0/query"
)
PAGE_SIZE = 2000


def load_report_counts():
    tls = ssl.SSLContext(ssl.PROTOCOL_TLS_CLIENT)
    tls.load_default_certs()

    def query(**params):
        args = {"where": "reportdate IS NOT NULL", "f": "json", **params}
        with urlopen(SOURCE + "?" + urlencode(args), context=tls, timeout=45) as response:
            data = json.load(response)
        if "error" in data:
            raise RuntimeError(f"ArcGIS rejected the query ({data['error'].get('code')})")
        return data

    expected = query(returnCountOnly="true")["count"]
    seen = set()
    daily = Counter()
    rejected = 0
    for offset in range(0, expected, PAGE_SIZE):
        features = query(
            outFields="OBJECTID,reportdate", outSR=4326, returnGeometry="true",
            orderByFields="OBJECTID ASC", resultOffset=offset, resultRecordCount=PAGE_SIZE,
        )["features"]
        if len(features) != min(PAGE_SIZE, expected - offset):
            raise RuntimeError("ArcGIS page length differs from the snapshot count")
        for feature in features:
            attrs = feature["attributes"]
            if attrs["OBJECTID"] in seen:
                raise RuntimeError("ArcGIS duplicated an object ID")
            seen.add(attrs["OBJECTID"])
            geometry = feature.get("geometry") or {}
            lon, lat = geometry.get("x"), geometry.get("y")
            if not (
                isinstance(lon, (float, int)) and isinstance(lat, (float, int))
                and -80.50 <= lon <= -80.05 and 25.60 <= lat <= 26.00
            ):
                rejected += 1
                continue
            day = datetime.fromtimestamp(attrs["reportdate"] / 1000, timezone.utc).date()
            daily[day, h3.geo_to_h3(lat, lon, 9)] += 1
    if query(returnCountOnly="true")["count"] != expected or len(seen) != expected:
        raise RuntimeError("Source row count changed during extraction")
    return expected, rejected, daily


def evaluate(output: Path) -> dict:
    fetched, rejected, daily = load_report_counts()
    rows = sorted(daily.items())
    snapshot = [
        {"day": day.isoformat(), "cell": cell, "count": count}
        for (day, cell), count in rows
    ]
    snapshot_bytes = json.dumps(snapshot, separators=(",", ":")).encode()
    snapshot_hash = sha256(snapshot_bytes).hexdigest()
    dataset = build_temporal_samples(
        ForecastObservation(observed_date=day, h3_cell=cell, event_count=count)
        for (day, cell), count in rows
    )
    split = chronological_split(dataset)
    partitions = {}
    for name in ("train", "validation", "test"):
        partition = getattr(split, name)
        if {sample.horizon_days for sample in partition} != {7, 30}:
            raise RuntimeError(f"The {name} partition lacks one or more horizons")
        partitions[name] = {
            "samples": len(partition),
            "first_cutoff": str(min(sample.cutoff for sample in partition)),
            "last_cutoff": str(max(sample.cutoff for sample in partition)),
            "last_label_day": str(max(sample.target_end for sample in partition)),
        }

    fit = fit_xgboost_candidate(split.train, split.validation, split.test, FEATURE_SCHEMA)
    metric_groups = {}
    for name, indices in (
        ("all", range(len(split.test))),
        ("7_days", [i for i, sample in enumerate(split.test) if sample.horizon_days == 7]),
        ("30_days", [i for i, sample in enumerate(split.test) if sample.horizon_days == 30]),
    ):
        actual = tuple(split.test[i].target for i in indices)
        baseline = tuple(
            split.test[i].features["frequency"] * split.test[i].horizon_days for i in indices
        )
        predicted = tuple(max(0.0, fit.predictions[i]) for i in indices)
        metric_groups[name] = {
            "baseline": _metrics(actual, baseline).as_dict(),
            "candidate": _metrics(actual, predicted).as_dict(),
        }
    version = "miami-city-reports-pilot-" + snapshot_hash[:12]
    report = {
        "status": "PILOT_ONLY",
        "version": version,
        "source": SOURCE,
        "timestamp_basis": "reportdate UTC",
        "sample_scope": "windows with at least one report in the target",
        "h3_resolution": 9,
        "fetched_rows": fetched,
        "rejected_geometry_rows": rejected,
        "daily_h3_aggregates": len(rows),
        "h3_cells": len({cell for _, cell in daily}),
        "observed_days": len({day for day, _ in daily}),
        "source_start": str(dataset.source_start),
        "source_end": str(dataset.source_end),
        "partitions": partitions,
        "metrics": metric_groups,
        "snapshot_sha256": snapshot_hash,
        "model_sha256": sha256(fit.model_bytes).hexdigest(),
    }
    output.mkdir(parents=True, exist_ok=True)
    (output / f"daily-h3-{snapshot_hash[:12]}.json").write_bytes(snapshot_bytes)
    (output / f"{version}.json").write_bytes(fit.model_bytes)
    (output / f"{version}-report.json").write_text(
        json.dumps(report, indent=2) + "\n", encoding="utf-8"
    )
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    print(json.dumps(evaluate(parser.parse_args().output), indent=2))
