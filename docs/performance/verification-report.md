# Performance and Capacity Verification (ART-12, Sprint 4)

## Workload assumptions

The checked-in workload models a five-minute steady state with 1,000 virtual users,
two seconds of think time after each request, and an 80:20 read/write request mix.
The scenario weights are 30% standard pages, 30% ordinary searches, 10% artwork
metadata updates, 10% bids, 5% recommendations, and 15% thumbnail deliveries.
Recommendation traffic is excluded unless `PERF_RECOMMENDATIONS_ENABLED` is true.

Use one prepared staging fixture per virtual user. A fixture supplies an
`accessToken`, an owned `artworkId`, an eligible `auctionId`, a starting
`bidAmount`, a positive `bidIncrement`, and a pre-generated `thumbnailUrl`. The
runner increases each user's bid by that increment on each iteration. Use
representative production-size
records and images; each thumbnail response is fully downloaded and capped at 1 MiB.
The target environment should be warmed by ordinary application startup only; the
measurement includes each user's first request and does not add a hidden warm-up
period. ART-5 bids require distinct eligible auctions (or otherwise independently
valid test data) so simultaneous writers do not invalidate each other's bids.

These are explicit benchmark assumptions, not measurements of current production
traffic. Adjust `scripts/performance/scenarios.json` when the agreed workload differs.

## Test environment

| Item | Local verification environment | Performance environment |
| --- | --- | --- |
| Hardware | Not recorded; no application benchmark was run locally | GitHub Actions `ubuntu-latest` load generator; staging target hardware must be recorded with each run |
| OS | Windows (repository workspace) | Linux runner; target OS not reported by the harness |
| Runtime | Node.js 24 harness; Java 21 project target | Node.js 24 load generator; target JVM/version must be recorded by deployment |
| Database | No database involved in harness self-tests | PostgreSQL 17 is the documented application database; staging version/config must be recorded |
| Topology | No standalone service or container was started | Deployed frontend/API, PostgreSQL, and optional Discovery service; actual topology and replica counts must be recorded |

## Results

No application performance or capacity target has been measured locally. A
measurement requires prepared data and an externally deployed, production-like
environment.

Local validation status:

- `node --test scripts/performance/load-test.test.mjs` and the harness self-test
  could not run because Node.js is not installed in this workspace.
- `.\mvnw.cmd -q test` was attempted from `backend/` with Docker discovery disabled,
  then stopped at the 120-second limit. At that point, 98 completed Surefire XML
  suites reported 565 tests total: 532 passed, 0 failures, 0 errors, and 33 skipped.
  The full 648-test suite did not complete, so the remaining tests are unverified.

| NFR | Target | Measured result | Status / reason |
| --- | --- | --- | --- |
| NFR-P01 | Standard page p95 ≤ 2 s | Not measured | Deferred — requires deployed frontend/API and representative dataset. |
| NFR-P02 | Ordinary search p95 ≤ 2 s | Not measured | Deferred — requires populated search dataset and deployed API/database. |
| NFR-P03 | Artwork metadata update p95 ≤ 2 s | Not measured | Deferred — requires authenticated artist fixtures and writable staging records. |
| NFR-P04 | Bid submission p95 ≤ 1 s | Not measured | Deferred — requires distinct eligible auction fixtures and bidder credentials; ART-5 bid correctness is covered by backend tests, not latency measurements. |
| NFR-P05 | Recommendations p95 ≤ 3 s when enabled | Not measured | Deferred — requires recommendations enabled and a configured Discovery/staging topology. |
| NFR-P06 | Every thumbnail response ≤ 3 s | Not measured | Deferred — requires prepared thumbnail URLs and a defined staging/CDN/cache condition; response cap is 1 MiB. |
| NFR-P07 | 1,000 concurrent virtual users | Not measured | Deferred — requires staging capacity, 1,000 prepared fixtures, and a five-minute run. No 1,000-user local run was attempted. |

## Bottlenecks and actions

No measured bottlenecks were identified because no application load was generated.
No performance optimization was made; any optimization should follow a measured
staging result and be reviewed separately.

The harness reports p95 latency (and maximum latency for each thumbnail response),
request and failure counts, response bytes,
virtual users with at least one request, and peak simultaneous in-flight requests.
Its gates fail an enabled scenario when it has fewer than 100 samples, any failed
request, or a p95 above its threshold. Capacity passes only when the configured
user count and duration are met, all users issue a request, and every enabled
scenario passes.

## Reproduction

1. Deploy the application to a production-like staging environment with monitoring
   and a representative dataset. Do not run the capacity profile against a
   developer workstation or an unapproved environment.
2. Prepare one JSON fixture per virtual user. Each record must include
   `accessToken`, `artworkId`, `auctionId`, `bidAmount`, `bidIncrement`, and
   `thumbnailUrl`.
   Ensure artwork ownership, bid eligibility, and independent auction state. Keep
   credentials out of the repository.
3. Configure the protected `performance-staging` GitHub Environment with required
   reviewers, HTTPS variable `PERF_TARGET_URL`, and protected secrets
   `PERF_USER_FIXTURES_URL` (an HTTPS endpoint
   returning the fixture array) and `PERF_USER_FIXTURES_BEARER_TOKEN` (read-only
   access token), and set repository variable `PERF_RECOMMENDATIONS_ENABLED` to
   `true` when recommendations are deployed and should be included. The endpoint
   must return one fixture per virtual user; fixture contents and credentials are
   not logged.
4. Run **Performance verification** from Actions with `virtual_users: 1000` and
   `duration_seconds: 300`. The workflow sends requests only to the configured
   staging URL; it does not start the application, Docker, or Testcontainers.
5. Save the workflow JSON result and record target hardware, JVM flags/version,
   PostgreSQL version/configuration, topology/replicas, dataset size, image/cache
   condition, and run date alongside it. The harness never prints fixture values
   or request headers.

For the no-network checks:

```text
node --test scripts/performance/load-test.test.mjs
node scripts/performance/load-test.mjs --self-test
```

## Deferred work and gaps

- **ART-12:** Run the full seven-target verification against an approved staging
  deployment and attach measured environment details/results.
- **ART-5:** Provision isolated, eligible auction/bidder fixtures for the bid
  latency scenario; existing ART-5 tests validate behavior, not p95 latency.
- **ART-74 / ART-106:** The OpenAPI specification documents
  `/api/v1/discovery/recommendations`, but no backend recommendation controller is
  currently present. Implement/enable and provision this route before measuring
  NFR-P05.
- **ART-37:** Confirm the staging thumbnail URL represents the agreed thumbnail
  transformation and cache state. The current backend media endpoint delivers
  media bytes; the harness accepts a CDN thumbnail URL for a separate delivery
  target.
- **ART-12:** Provision an approved HTTPS fixture service with 1,000 non-production
  user fixtures and a read-only bearer token before enabling the staging workflow.
