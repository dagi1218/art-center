import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import {
  evaluateScenario,
  percentile,
  renderTemplate,
  validateConfiguration,
} from "./load-test.mjs";

test("scenario configuration covers each requested latency target", async () => {
  const config = JSON.parse(await readFile(new URL("./scenarios.json", import.meta.url), "utf8"));

  assert.doesNotThrow(() => validateConfiguration(config));
  assert.deepEqual(
    config.scenarios.map((scenario) => scenario.nfr),
    ["NFR-P01", "NFR-P02", "NFR-P03", "NFR-P04", "NFR-P05", "NFR-P06"],
  );
});

test("p95 uses nearest-rank and empty samples remain unmeasured", () => {
  assert.equal(percentile([5, 1, 4, 2, 3], 0.95), 5);
  assert.equal(percentile([], 0.95), null);
});

test("scenario passes only with enough successful requests under its threshold", () => {
  const scenario = { thresholdMs: 2000 };

  assert.equal(evaluateScenario(scenario, [100, 120, 150], 0, 3).status, "PASS");
  assert.equal(evaluateScenario(scenario, [100, 120, 2200], 0, 3).status, "FAIL");
  assert.equal(evaluateScenario(scenario, [100, 120], 0, 3).status, "FAIL");
  assert.equal(evaluateScenario(scenario, [100, 120, 150], 1, 3).status, "FAIL");
});

test("thumbnail delivery can enforce a per-request maximum rather than p95", () => {
  const scenario = { thresholdMs: 3000, latencyMetric: "max" };

  assert.equal(evaluateScenario(scenario, [100, 120, 3000], 0, 3).status, "PASS");
  assert.equal(evaluateScenario(scenario, [100, 120, 3001], 0, 3).status, "FAIL");
});

test("request templates resolve per-user fixtures and reject missing values", () => {
  assert.equal(
    renderTemplate("/artworks/{{fixture.artworkId}}/{{userIndex}}/{{uuid}}/{{bidAmount}}", {
      fixture: { artworkId: "art-7" },
      userIndex: 12,
      uuid: "request-id",
      bidAmount: "101.25",
    }),
    "/artworks/art-7/12/request-id/101.25",
  );
  assert.throws(() => renderTemplate("{{fixture.missing}}", { fixture: {} }), /Missing template value/);
});
