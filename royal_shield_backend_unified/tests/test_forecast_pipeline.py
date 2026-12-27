from dataclasses import dataclass
from datetime import date, timedelta

import h3

from services.forecast.pipeline import run_miami_dade_training
from services.forecast.models import ForecastObservation
from services.forecast.training import build_temporal_samples, chronological_split


def _daily_observations(days: int) -> list[ForecastObservation]:
    first_day = date(2026, 1, 1)
    cell = h3.geo_to_h3(25.76, -80.19, 9)
    return [
        ForecastObservation(
            observed_date=first_day + timedelta(days=offset),
            h3_cell=cell,
            event_count=1,
        )
        for offset in range(days)
    ]


def test_training_ignores_labels_cut_short_by_the_snapshot() -> None:
    dataset = build_temporal_samples(_daily_observations(45))

    assert {sample.horizon_days for sample in dataset.samples} == {7, 30}
    assert max(sample.target_end for sample in dataset.samples) == dataset.source_end
    assert all(sample.target == sample.horizon_days for sample in dataset.samples)


def test_training_purges_labels_that_overlap_the_next_partition() -> None:
    dataset = build_temporal_samples(_daily_observations(200))
    split = chronological_split(dataset)

    assert all(
        {sample.horizon_days for sample in partition} == {7, 30}
        for partition in (split.train, split.validation, split.test)
    )
    assert max(sample.target_end for sample in split.train) < min(
        sample.cutoff for sample in split.validation
    )
    assert max(sample.target_end for sample in split.validation) < min(
        sample.cutoff for sample in split.test
    )


@dataclass(frozen=True)
class FakeTrainingResult:
    version: str
    promoted: bool
    safe_reason: str | None


def test_pipeline_aggregates_real_source_shape_persists_then_trains() -> None:
    class SourceClient:
        closed = False

        def fetch_layer(self, layer_id: int):
            assert layer_id == 4
            return iter(
                (
                    {
                        "attributes": {
                            "Incident_Date": "2026-10-14",
                            "District": "MIAMI-DADE",
                            "Grid": "1361",
                        },
                        "geometry": {"y": 25.7617, "x": -80.1918},
                    },
                )
            )

        def close(self) -> None:
            self.closed = True

    client = SourceClient()
    persisted: dict[str, object] = {}
    trained: dict[str, object] = {}
    training_result = FakeTrainingResult(
        version="forecast-verified",
        promoted=True,
        safe_reason=None,
    )

    def persist(_session, aggregates, *, source_dataset: str) -> int:
        rows = list(aggregates)
        persisted["rows"] = rows
        persisted["source_dataset"] = source_dataset
        return len(rows)

    def train(_session, *, min_samples: int, horizons: tuple[int, ...]):
        trained["min_samples"] = min_samples
        trained["horizons"] = horizons
        return training_result

    result = run_miami_dade_training(
        session=object(),
        layer_id=4,
        event_type="verified_pcb_record",
        resolution=9,
        min_samples=12,
        horizons=(7, 30),
        client=client,
        persist=persist,
        train=train,
    )

    rows = persisted["rows"]
    assert len(rows) == 1
    assert rows[0].event_type == "verified_pcb_record"
    assert h3.h3_is_valid(rows[0].h3_cell)
    assert persisted["source_dataset"] == "PCB_Report"
    assert trained == {"min_samples": 12, "horizons": (7, 30)}
    assert result.inserted_observations == 1
    assert result.training is training_result
    assert client.closed is True
