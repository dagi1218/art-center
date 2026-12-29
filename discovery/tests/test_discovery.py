import json
from datetime import datetime, timedelta, timezone
from io import BytesIO

from fastapi.testclient import TestClient
from PIL import Image

from app.core.config import get_settings
from app.main import app
from app.schemas.models import (
    EngagementCandidate,
    EngagementEvent,
    EngagementScoringRequest,
)
from app.services.popularity import rank_popular, rank_trending
from app.services.similarity import extract_color_histogram, search_similar_artworks

client = TestClient(app)


def _sample_png_bytes(color: tuple[int, int, int] = (212, 175, 55)) -> bytes:
    buf = BytesIO()
    Image.new("RGB", (32, 32), color=color).save(buf, format="PNG")
    return buf.getvalue()


def test_health() -> None:
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "UP"


def test_internal_endpoints_require_valid_internal_token() -> None:
    rec_resp = client.post(
        "/v1/recommendations",
        json={"userId": "u1", "candidateArtworkIds": ["aw01", "aw02"]},
    )
    assert rec_resp.status_code == 401

    sim_resp = client.post(
        "/v1/similarity/search",
        headers={"X-Internal-Token": "wrong-token"},
        files={"file": ("sample.png", BytesIO(_sample_png_bytes()), "image/png")},
    )
    assert sim_resp.status_code == 401


def test_recommendations_rejects_blank_user_id() -> None:
    token = get_settings().discovery_internal_token
    response = client.post(
        "/v1/recommendations",
        headers={"X-Internal-Token": token},
        json={"userId": "   ", "candidateArtworkIds": ["aw01"]},
    )
    assert response.status_code == 422


def test_recommendations_boosts_preferred_category_metadata() -> None:
    token = get_settings().discovery_internal_token
    response = client.post(
        "/v1/recommendations",
        headers={"X-Internal-Token": token},
        json={
            "userId": "u1",
            "preferredCategories": ["Sculpture"],
            "candidateArtworkIds": ["aw01", "aw02"],
            "candidateMetadata": [
                {"artworkId": "aw01", "category": "Painting"},
                {"artworkId": "aw02", "category": "Sculpture"},
            ],
            "limit": 2,
        },
    )
    assert response.status_code == 200
    body = response.json()
    assert len(body["results"]) == 2
    assert body["results"][0]["artworkId"] == "aw02"


def test_personalized_recommendations_endpoint_excludes_private_candidates() -> None:
    token = get_settings().discovery_internal_token
    response = client.post(
        "/v1/recommendations/personalized",
        headers={"X-Internal-Token": token},
        json={
            "candidates": [
                {"artworkId": "private", "isPublic": False, "editorialRank": 1},
                {"artworkId": "public", "isPublic": True},
            ],
            "editorialArtworkIds": ["private"],
            "limit": 2,
        },
    )

    assert response.status_code == 200
    assert [item["artworkId"] for item in response.json()["results"]] == ["public"]


def test_similarity_search_validates_image_and_returns_advisory_notice() -> None:
    token = get_settings().discovery_internal_token

    response = client.post(
        "/v1/similarity/search",
        headers={"X-Internal-Token": token},
        files={"file": ("sample.png", BytesIO(_sample_png_bytes()), "image/png")},
    )
    assert response.status_code == 200
    body = response.json()
    assert "advisoryNotice" in body
    assert body["results"] == []


def test_similarity_search_rejects_non_image_or_corrupt_bytes() -> None:
    token = get_settings().discovery_internal_token

    non_image = client.post(
        "/v1/similarity/search",
        headers={"X-Internal-Token": token},
        files={"file": ("notes.txt", BytesIO(b"hello"), "text/plain")},
    )
    assert non_image.status_code == 400

    corrupt = client.post(
        "/v1/similarity/search",
        headers={"X-Internal-Token": token},
        files={"file": ("bad.png", BytesIO(b"not-an-image"), "image/png")},
    )
    assert corrupt.status_code == 400


def test_similarity_ranks_matching_histogram_highest() -> None:
    gold = _sample_png_bytes((212, 175, 55))
    blue = _sample_png_bytes((20, 40, 200))
    index = {
        "aw-blue": extract_color_histogram(blue),
        "aw-gold": extract_color_histogram(gold),
    }

    matches = search_similar_artworks(gold, index=index, limit=2)
    assert len(matches) == 2
    assert matches[0].artwork_id == "aw-gold"
    assert matches[0].score > matches[1].score


def test_similar_by_image_ranks_visible_eligible_candidates_with_disclaimer() -> None:
    token = get_settings().discovery_internal_token
    reference = _sample_png_bytes((212, 175, 55))
    gold_features = extract_color_histogram(reference).tolist()
    blue_features = extract_color_histogram(_sample_png_bytes((20, 40, 200))).tolist()
    candidate_data = [
        {
            "artworkId": "gold",
            "isVisible": True,
            "isEligible": True,
            "visualFeatures": gold_features,
        },
        {
            "artworkId": "blue",
            "isVisible": True,
            "isEligible": True,
            "visualFeatures": blue_features,
        },
        {
            "artworkId": "hidden",
            "isVisible": False,
            "isEligible": True,
            "visualFeatures": gold_features,
        },
        {
            "artworkId": "ineligible",
            "isVisible": True,
            "isEligible": False,
            "visualFeatures": gold_features,
        },
    ]

    response = client.post(
        "/v1/recommendations/similar-by-image",
        headers={"X-Internal-Token": token},
        files={"file": ("reference.png", BytesIO(reference), "image/png")},
        data={"candidates": json.dumps(candidate_data)},
    )

    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "ok"
    assert [item["artworkId"] for item in body["results"]] == ["gold", "blue"]
    assert all(
        term in body["advisoryNotice"]
        for term in ("authenticity", "ownership", "copyright", "provenance")
    )


def test_similar_by_image_rejects_unsupported_and_corrupt_reference() -> None:
    token = get_settings().discovery_internal_token
    candidates = {"candidates": "[]"}

    unsupported = client.post(
        "/v1/recommendations/similar-by-image",
        headers={"X-Internal-Token": token},
        files={"file": ("notes.gif", BytesIO(b"image"), "image/gif")},
        data=candidates,
    )
    corrupt = client.post(
        "/v1/recommendations/similar-by-image",
        headers={"X-Internal-Token": token},
        files={"file": ("bad.png", BytesIO(b"not-an-image"), "image/png")},
        data=candidates,
    )

    assert unsupported.status_code == 400
    assert unsupported.json()["detail"]["code"] == "INVALID_REFERENCE_IMAGE"
    assert corrupt.status_code == 400
    assert corrupt.json()["detail"]["code"] == "INVALID_REFERENCE_IMAGE"


def test_similar_by_image_rejects_oversize_reference(monkeypatch) -> None:
    token = get_settings().discovery_internal_token
    monkeypatch.setattr(get_settings(), "max_image_bytes", 16)
    response = client.post(
        "/v1/recommendations/similar-by-image",
        headers={"X-Internal-Token": token},
        files={"file": ("reference.png", BytesIO(_sample_png_bytes()), "image/png")},
        data={"candidates": "[]"},
    )

    assert response.status_code == 413
    assert response.json()["detail"]["code"] == "REFERENCE_IMAGE_TOO_LARGE"


def test_similar_by_image_returns_safe_fallback_on_scoring_failure(monkeypatch) -> None:
    from app.api import routes

    def fail_scoring(*args, **kwargs):
        raise RuntimeError("model unavailable")

    monkeypatch.setattr(routes, "rank_similar_candidates", fail_scoring)
    token = get_settings().discovery_internal_token
    response = client.post(
        "/v1/recommendations/similar-by-image",
        headers={"X-Internal-Token": token},
        files={"file": ("reference.png", BytesIO(_sample_png_bytes()), "image/png")},
        data={"candidates": "[]"},
    )

    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "unavailable"
    assert body["error"] == "SIMILARITY_UNAVAILABLE"
    assert body["results"] == []
    assert "provenance" in body["advisoryNotice"]


def test_prod_env_rejects_dev_default_token(monkeypatch) -> None:
    monkeypatch.setenv("DISCOVERY_ENV", "prod")
    monkeypatch.setenv("DISCOVERY_INTERNAL_TOKEN", "dev-internal-token-change-me")
    get_settings.cache_clear()
    try:
        response = client.post(
            "/v1/recommendations",
            headers={"X-Internal-Token": "dev-internal-token-change-me"},
            json={"userId": "u1", "candidateArtworkIds": ["aw01"]},
        )
        assert response.status_code == 503
    finally:
        get_settings.cache_clear()


def test_prod_startup_fails_fast_with_dev_default_token(monkeypatch) -> None:
    import pytest

    monkeypatch.setenv("DISCOVERY_ENV", "prod")
    monkeypatch.setenv("DISCOVERY_INTERNAL_TOKEN", "dev-internal-token-change-me")
    get_settings.cache_clear()
    try:
        with pytest.raises(RuntimeError, match="not configured safely"):
            with TestClient(app):
                pass
    finally:
        get_settings.cache_clear()


def _engagement_request(events: list[dict], as_of: datetime) -> EngagementScoringRequest:
    return EngagementScoringRequest(
        candidates=[
            EngagementCandidate(artworkId="recent"),
            EngagementCandidate(artworkId="longterm"),
            EngagementCandidate(artworkId="hidden", isVisible=False),
        ],
        events=[EngagementEvent(**event) for event in events],
        asOf=as_of,
        limit=10,
    )


def test_engagement_scoring_collects_all_signal_types_and_excludes_hidden() -> None:
    now = datetime(2026, 12, 28, tzinfo=timezone.utc)
    events = [
        {"artworkId": "recent", "eventType": "view", "userId": "u1", "occurredAt": now},
        {"artworkId": "recent", "eventType": "favorite", "userId": "u2", "occurredAt": now},
        {"artworkId": "recent", "eventType": "save", "userId": "u3", "occurredAt": now},
        {"artworkId": "recent", "eventType": "follow", "userId": "u4", "occurredAt": now},
        {"artworkId": "recent", "eventType": "inquiry", "userId": "u5", "occurredAt": now},
        {
            "artworkId": "recent",
            "eventType": "exhibition_interest",
            "userId": "u6",
            "occurredAt": now,
        },
        {"artworkId": "hidden", "eventType": "inquiry", "userId": "u7", "occurredAt": now},
    ]
    request = _engagement_request(events, now)

    trending = rank_trending(request)
    popular = rank_popular(request)

    assert [item.artwork_id for item in trending] == ["recent", "longterm"]
    assert [item.artwork_id for item in popular] == ["recent", "longterm"]
    assert trending[0].score > trending[1].score


def test_trending_prefers_recent_momentum_over_old_popularity() -> None:
    now = datetime(2026, 12, 28, tzinfo=timezone.utc)
    request = EngagementScoringRequest(
        candidates=[
            EngagementCandidate(artworkId="recent"),
            EngagementCandidate(artworkId="old"),
        ],
        events=[
            EngagementEvent(
                artworkId="recent",
                eventType="save",
                userId="u1",
                occurredAt=now - timedelta(hours=1),
            ),
            EngagementEvent(
                artworkId="old",
                eventType="save",
                userId="u2",
                occurredAt=now - timedelta(days=20),
            ),
            EngagementEvent(
                artworkId="old",
                eventType="save",
                userId="u3",
                occurredAt=now - timedelta(days=21),
            ),
        ],
        asOf=now,
    )

    trending = rank_trending(request)
    popular = rank_popular(request)
    assert trending[0].artwork_id == "recent"
    assert popular[0].artwork_id == "old"


def test_duplicate_and_abusive_events_are_capped_and_bot_weighted() -> None:
    now = datetime(2026, 12, 28, tzinfo=timezone.utc)
    request = EngagementScoringRequest(
        candidates=[EngagementCandidate(artworkId="a")],
        events=[
            EngagementEvent(
                artworkId="a",
                eventType="view",
                eventId="same-event",
                userId="u1",
                occurredAt=now,
            ),
            EngagementEvent(
                artworkId="a",
                eventType="view",
                eventId="same-event",
                userId="u1",
                occurredAt=now,
            ),
            *[
                EngagementEvent(
                    artworkId="a",
                    eventType="view",
                    userId="u1",
                    occurredAt=now,
                )
                for _ in range(10)
            ],
            *[
                EngagementEvent(
                    artworkId="a",
                    eventType="view",
                    userId="bot",
                    occurredAt=now,
                    isBot=True,
                )
                for _ in range(3)
            ],
        ],
        asOf=now,
    )

    result = rank_popular(request)[0]
    assert result.score < 4.0


def test_missing_signals_return_empty_or_stable_eligible_order() -> None:
    now = datetime(2026, 12, 28, tzinfo=timezone.utc)
    request = EngagementScoringRequest(
        candidates=[
            EngagementCandidate(artworkId="a"),
            EngagementCandidate(artworkId="b"),
        ],
        events=[],
        asOf=now,
    )
    assert rank_trending(request)[0].artwork_id == "a"
    assert rank_popular(request)[1].artwork_id == "b"

    token = get_settings().discovery_internal_token
    response = client.post(
        "/v1/discovery/trending",
        headers={"X-Internal-Token": token},
        json={"candidates": [], "events": []},
    )
    assert response.status_code == 200
    assert response.json()["status"] == "ok"
    assert response.json()["results"] == []


def test_trending_endpoint_uses_recent_window_and_excludes_hidden() -> None:
    token = get_settings().discovery_internal_token
    response = client.post(
        "/v1/discovery/popular",
        headers={"X-Internal-Token": token},
        json={
            "candidates": [
                {"artworkId": "public", "isPublic": True},
                {"artworkId": "private", "isPublic": False},
            ],
            "events": [
                {"artworkId": "public", "eventType": "save", "userId": "u1"},
                {"artworkId": "private", "eventType": "inquiry", "userId": "u2"},
            ],
        },
    )
    assert response.status_code == 200
    assert [item["artworkId"] for item in response.json()["results"]] == ["public"]
