from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from fastapi import FastAPI

from app.api.routes import router
from app.core.config import get_settings
from app.core.security import validate_runtime_security


@asynccontextmanager
async def lifespan(_app: FastAPI) -> AsyncIterator[None]:
    settings = get_settings()
    if settings.discovery_env.strip().lower() == "prod":
        validate_runtime_security(settings)
    yield


app = FastAPI(
    title="ArtCenter Discovery Service",
    version="0.1.0",
    description="Specialized recommendation and visual similarity component (ART-106).",
    lifespan=lifespan,
)
app.include_router(router)
