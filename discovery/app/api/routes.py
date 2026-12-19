from fastapi import APIRouter, Depends, File, HTTPException, Query, UploadFile, status

from app.core.config import get_settings
from app.core.security import verify_internal_token
from app.schemas.models import (
    RecommendationRequest,
    RecommendationResponse,
    SimilaritySearchResponse,
)
from app.services.recommender import rank_recommendations
from app.services.similarity import search_similar_artworks

router = APIRouter()


@router.get("/health", tags=["Operations"])
def health() -> dict[str, str]:
    return {"status": "UP", "service": "artcenter-discovery"}


@router.post(
    "/v1/recommendations",
    response_model=RecommendationResponse,
    dependencies=[Depends(verify_internal_token)],
    tags=["Discovery"],
)
def recommendations(payload: RecommendationRequest) -> RecommendationResponse:
    return RecommendationResponse(results=rank_recommendations(payload))


@router.post(
    "/v1/similarity/search",
    response_model=SimilaritySearchResponse,
    dependencies=[Depends(verify_internal_token)],
    tags=["Discovery"],
)
async def similarity_search(
    file: UploadFile = File(...),
    limit: int = Query(default=8, ge=1, le=50),
) -> SimilaritySearchResponse:
    settings = get_settings()
    if file.content_type and not file.content_type.lower().startswith("image/"):
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Reference file must be an image.",
        )

    raw = await file.read()
    if not raw:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Uploaded image file must not be empty.",
        )
    if len(raw) > settings.max_image_bytes:
        raise HTTPException(
            status_code=status.HTTP_413_CONTENT_TOO_LARGE,
            detail="Uploaded image exceeds maximum allowed discovery payload size.",
        )

    try:
        results = search_similar_artworks(raw, limit=limit)
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=str(exc),
        ) from exc
    return SimilaritySearchResponse(results=results)
