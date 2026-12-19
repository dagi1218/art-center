from io import BytesIO

from fastapi.testclient import TestClient
from PIL import Image

from app.core.config import get_settings
from app.main import app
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
