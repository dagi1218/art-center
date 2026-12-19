FROM python:3.12-slim

WORKDIR /app
RUN addgroup --system discovery && adduser --system --ingroup discovery discovery
COPY pyproject.toml .
RUN pip install --no-cache-dir .

COPY --chown=discovery:discovery app ./app
USER discovery
EXPOSE 8001
HEALTHCHECK --interval=15s --timeout=5s --start-period=10s --retries=5 \
  CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8001/health')" || exit 1
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8001"]
