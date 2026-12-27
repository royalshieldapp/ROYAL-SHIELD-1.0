"""Forecast endpoints that never fabricate a risk prediction."""

from datetime import date, datetime, timedelta, timezone

import h3
from fastapi import APIRouter, Body, Depends, HTTPException, Query
from pydantic import BaseModel, Field
from sqlalchemy.orm import Session
from sqlalchemy.exc import SQLAlchemyError
from sqlalchemy import select

from api.schemas.forecast import raise_forecast_unavailable
from services.forecast.artifact_store import ArtifactStoreError, LoadedArtifact, PostgresArtifactStore
from services.forecast.inference import CellPrediction, ForecastInferenceService, InferenceUnavailableError
from services.forecast.models import ForecastTrainingRun
from services.geospatial.database.connection import get_db

router = APIRouter(prefix="/api/v1", tags=["Predictions"])


class LocationInput(BaseModel):
    lat: float = Field(..., ge=-90, le=90)
    lng: float = Field(..., ge=-180, le=180)


class PredictRiskRequest(BaseModel):
    locations: list[LocationInput] = Field(..., min_length=1, max_length=100)
    prediction_date: date | None = None


def _risk_level(score: float) -> str:
    if score >= 75:
        return "CRITICAL"
    if score >= 50:
        return "HIGH"
    return "MEDIUM" if score >= 25 else "LOW"


def _prediction_metadata(result: CellPrediction) -> dict:
    return {
        "status": result.status,
        "data_freshness": result.data_freshness.isoformat(),
        "sources": list(result.sources),
        "model_version": result.model_version,
        "confidence": None,
    }


def _horizon_days(as_of: date, prediction_date: date) -> int:
    days = (prediction_date - as_of).days
    if not 1 <= days <= 90:
        raise HTTPException(status_code=422, detail="prediction_date must be 1 to 90 days in the future")
    return days


def _validate_h3_cell(h3_cell: str) -> None:
    if not h3.h3_is_valid(h3_cell):
        raise HTTPException(status_code=422, detail="h3_cell must be a valid H3 cell ID")


def _trained_horizons(db: Session, artifact: LoadedArtifact) -> list[int]:
    horizons = artifact.metrics.get("horizons")
    if horizons is None:
        records = db.scalars(select(ForecastTrainingRun.horizons).where(
            ForecastTrainingRun.version == artifact.version,
            ForecastTrainingRun.artifact_sha256 == artifact.sha256,
            ForecastTrainingRun.promoted.is_(True),
        )).all()
        if len(records) == 1:
            horizons = records[0]
    if not isinstance(horizons, list) or not horizons or any(
        type(days) is not int or days < 1 for days in horizons
    ):
        raise InferenceUnavailableError("trained horizons are unavailable")
    return sorted(set(horizons))


@router.post("/predict/risk")
async def predict_risk(
    request: PredictRiskRequest = Body(...),
    db: Session = Depends(get_db),
):
    """Run verified inference from one active durable artifact."""

    as_of = date.today()
    prediction_date = request.prediction_date or (as_of + timedelta(days=7))
    horizon_days = _horizon_days(as_of, prediction_date)
    try:
        if not hasattr(db, "scalars"):
            raise_forecast_unavailable("No approved model artifact is available")
        artifact = PostgresArtifactStore(db).load_active()
        resolution = artifact.metrics.get("h3_resolution")
        if not isinstance(resolution, int) or not 0 <= resolution <= 15:
            raise InferenceUnavailableError("artifact H3 resolution is unavailable")
        service = ForecastInferenceService(db)
        predictions = []
        cell_results = []
        for location in request.locations:
            h3_cell = h3.geo_to_h3(location.lat, location.lng, resolution)
            result = service.predict_cell(
                h3_cell,
                horizon_days=horizon_days,
                as_of=as_of,
                artifact=artifact,
            )
            cell_results.append(result)
            predictions.append({
                "location": {"lat": location.lat, "lng": location.lng},
                "h3_cell": result.h3_cell,
                "predicted_event_count": result.predicted_event_count,
                "predicted_risk_score": result.risk_score,
                "predicted_risk_level": _risk_level(result.risk_score),
                "confidence": None,
                "prediction_date": prediction_date.isoformat(),
            })
        statuses = {item.status for item in cell_results}
        status = "DEGRADED" if "DEGRADED" in statuses else "READY"
        freshness = min(item.data_freshness for item in cell_results)
        sources = sorted({source for item in cell_results for source in item.sources})
        return {
            "status": status,
            "predictions": predictions,
            "total_requested": len(request.locations),
            "total_predicted": len(predictions),
            "prediction_date": prediction_date.isoformat(),
            "generated_at": datetime.now(timezone.utc).isoformat(),
            "data_freshness": freshness.isoformat(),
            "sources": sources,
            "model_version": artifact.version,
            "confidence": None,
        }
    except (ArtifactStoreError, InferenceUnavailableError, SQLAlchemyError) as error:
        raise_forecast_unavailable(str(error))


@router.get("/predict/explain")
async def explain_prediction(
    h3_cell: str = Query(..., min_length=1, description="H3 cell ID"),
    prediction_date: date | None = Query(None, description="Prediction date"),
    db: Session = Depends(get_db),
):
    """Explain the active model's raw event-count estimate using TreeSHAP."""
    _validate_h3_cell(h3_cell)
    h3_cell = h3_cell.lower()
    as_of = date.today()
    prediction_date = prediction_date or as_of + timedelta(days=7)
    days = _horizon_days(as_of, prediction_date)
    try:
        artifact = PostgresArtifactStore(db).load_active()
        if days not in _trained_horizons(db, artifact):
            raise HTTPException(status_code=422, detail="prediction_date does not match a trained horizon")
        result = ForecastInferenceService(db).predict_cell(
            h3_cell, horizon_days=days, as_of=as_of, artifact=artifact, explain=True,
        )
    except (ArtifactStoreError, InferenceUnavailableError, SQLAlchemyError) as error:
        raise_forecast_unavailable(str(error))
    return {
        **_prediction_metadata(result),
        "h3_cell": h3_cell,
        "prediction_date": prediction_date.isoformat(),
        "risk_score": result.risk_score,
        "risk_level": _risk_level(result.risk_score),
        "top_factors": [
            {
                "feature": factor.feature,
                "value": factor.value,
                "contribution": factor.contribution,
                "direction": (
                    "positive" if factor.contribution > 0 else
                    "negative" if factor.contribution < 0 else "neutral"
                ),
            }
            for factor in sorted(result.contributions, key=lambda factor: -abs(factor.contribution))
        ],
        "natural_language": (
            "These factors explain changes from the model baseline in the estimated event count. "
            "They do not measure causation or probability."
        ),
    }


@router.get("/predict/trends")
async def get_trend_forecast(
    h3_cell: str = Query(..., min_length=1, description="H3 cell ID"),
    days: int = Query(30, ge=7, le=90, description="Forecast duration in days"),
    db: Session = Depends(get_db),
):
    """Return cumulative predictions at trained horizons within the requested period."""
    _validate_h3_cell(h3_cell)
    h3_cell = h3_cell.lower()
    as_of = date.today()
    try:
        artifact = PostgresArtifactStore(db).load_active()
        horizons = _trained_horizons(db, artifact)
        if days not in horizons:
            raise HTTPException(status_code=422, detail="days does not match a trained horizon")
        service = ForecastInferenceService(db)
        results = [
            service.predict_cell(h3_cell, horizon_days=horizon, as_of=as_of, artifact=artifact)
            for horizon in horizons if horizon <= days
        ]
    except (ArtifactStoreError, InferenceUnavailableError, SQLAlchemyError) as error:
        raise_forecast_unavailable(str(error))
    return {
        **_prediction_metadata(results[-1]),
        "h3_cell": h3_cell,
        "series_kind": "cumulative_event_count",
        "predictions": [
            {
                "horizon_days": result.horizon_days,
                "prediction_date": (as_of + timedelta(days=result.horizon_days)).isoformat(),
                "predicted_event_count": result.predicted_event_count,
                "predicted_risk_score": result.risk_score,
            }
            for result in results
        ],
    }
