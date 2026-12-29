import secrets

from fastapi import Header, HTTPException, status

from app.core.config import Settings, get_settings

DEV_DEFAULT_TOKEN = "dev-internal-token-change-me"


def is_token_config_safe(settings: Settings) -> bool:
    expected = settings.discovery_internal_token
    if not expected:
        return False
    if settings.discovery_env.strip().lower() == "prod" and expected == DEV_DEFAULT_TOKEN:
        return False
    return True


def validate_runtime_security(settings: Settings | None = None) -> None:
    """Fail fast at startup when prod runs without a non-default internal token."""
    active = settings or get_settings()
    if not is_token_config_safe(active):
        raise RuntimeError(
            "Internal service authentication is not configured safely for this environment."
        )


def verify_internal_token(
    x_internal_token: str | None = Header(default=None, alias="X-Internal-Token"),
) -> None:
    """Enforce internal-service authentication between Spring Boot and Discovery (ART-106)."""
    settings = get_settings()
    expected = settings.discovery_internal_token
    if not is_token_config_safe(settings):
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Internal service authentication is not configured safely for this environment.",
        )
    if not x_internal_token or not secrets.compare_digest(x_internal_token, expected):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid or missing internal service token.",
        )
