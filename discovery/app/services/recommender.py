from app.schemas.models import RecommendationRequest, ScoredArtwork


def rank_recommendations(request: RecommendationRequest) -> list[ScoredArtwork]:
    """Deterministic phased ranker boosting category matches while keeping baseline order."""
    preferred = {cat.strip().lower() for cat in request.preferred_categories if cat.strip()}
    category_by_id = {
        item.artwork_id: item.category.strip().lower()
        for item in request.candidate_metadata
        if item.category and item.category.strip()
    }

    ordered_ids: list[str] = []
    seen: set[str] = set()
    for raw_id in request.candidate_artwork_ids:
        cleaned = raw_id.strip()
        if cleaned and cleaned not in seen:
            seen.add(cleaned)
            ordered_ids.append(cleaned)
    for item in request.candidate_metadata:
        if item.artwork_id not in seen:
            seen.add(item.artwork_id)
            ordered_ids.append(item.artwork_id)

    total = max(len(ordered_ids), 1)
    ranked: list[ScoredArtwork] = []
    for idx, artwork_id in enumerate(ordered_ids):
        base_score = 0.7 - (idx / (total + 1)) * 0.5
        category_match = category_by_id.get(artwork_id) in preferred
        score = round(min(1.0, base_score + (0.25 if category_match else 0.0)), 4)
        ranked.append(ScoredArtwork(artwork_id=artwork_id, score=score))

    ranked.sort(key=lambda item: item.score, reverse=True)
    return ranked[: request.limit]
