from pydantic import BaseModel, Field, field_validator


class CandidateMetadata(BaseModel):
    artwork_id: str = Field(..., alias="artworkId", min_length=1, max_length=128)
    category: str | None = Field(default=None, max_length=80)

    model_config = {"populate_by_name": True}

    @field_validator("artwork_id")
    @classmethod
    def validate_artwork_id(cls, value: str) -> str:
        trimmed = value.strip()
        if not trimmed:
            raise ValueError("Candidate artworkId must not be blank.")
        return trimmed


class RecommendationRequest(BaseModel):
    user_id: str = Field(..., alias="userId", min_length=1, max_length=128)
    preferred_categories: list[str] = Field(default_factory=list, alias="preferredCategories")
    candidate_artwork_ids: list[str] = Field(
        default_factory=list,
        alias="candidateArtworkIds",
        max_length=500,
    )
    candidate_metadata: list[CandidateMetadata] = Field(
        default_factory=list,
        alias="candidateMetadata",
        max_length=500,
    )
    limit: int = Field(default=12, ge=1, le=100)

    model_config = {"populate_by_name": True}

    @field_validator("user_id")
    @classmethod
    def validate_user_id(cls, value: str) -> str:
        trimmed = value.strip()
        if not trimmed:
            raise ValueError("userId must not be blank.")
        return trimmed


class ScoredArtwork(BaseModel):
    artwork_id: str = Field(..., alias="artworkId")
    score: float

    model_config = {"populate_by_name": True}


class RecommendationResponse(BaseModel):
    results: list[ScoredArtwork]


class SimilaritySearchResponse(BaseModel):
    advisory_notice: str = Field(
        default=(
            "Visual similarity is provided for discovery only and is not proof of "
            "authenticity, ownership, copyright, or provenance."
        ),
        alias="advisoryNotice",
    )
    results: list[ScoredArtwork]

    model_config = {"populate_by_name": True}
