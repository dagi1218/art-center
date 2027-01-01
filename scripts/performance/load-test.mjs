#!/usr/bin/env node

import { readFile } from "node:fs/promises";
import { pathToFileURL } from "node:url";

const REQUIRED_SCENARIOS = ["NFR-P01", "NFR-P02", "NFR-P03", "NFR-P04", "NFR-P05", "NFR-P06"];
const TEMPLATE_PATTERN = /\{\{([^{}]+)\}\}/g;

export function percentile(values, fraction) {
  if (values.length === 0) {
    return null;
  }

  const ordered = [...values].sort((left, right) => left - right);
  return ordered[Math.max(0, Math.ceil(fraction * ordered.length) - 1)];
}

export function renderTemplate(value, context) {
  if (typeof value === "string") {
    return value.replace(TEMPLATE_PATTERN, (_match, expression) => {
      const result = expression.split(".").reduce((current, key) => {
        if (current === undefined || current === null || !(key in Object(current))) {
          throw new Error(`Missing template value: ${expression}`);
        }
        return current[key];
      }, context);

      if (result === undefined || result === null) {
        throw new Error(`Missing template value: ${expression}`);
      }
      return String(result);
    });
  }

  if (Array.isArray(value)) {
    return value.map((item) => renderTemplate(item, context));
  }

  if (value !== null && typeof value === "object") {
    return Object.fromEntries(
      Object.entries(value).map(([key, item]) => [key, renderTemplate(item, context)]),
    );
  }

  return value;
}

export function validateConfiguration(config) {
  if (!Number.isInteger(config.virtualUsers) || config.virtualUsers < 1) {
    throw new Error("virtualUsers must be a positive integer");
  }
  if (!Number.isFinite(config.durationSeconds) || config.durationSeconds < 1) {
    throw new Error("durationSeconds must be at least 1");
  }
  if (!Number.isFinite(config.thinkTimeMs) || config.thinkTimeMs < 0) {
    throw new Error("thinkTimeMs must be zero or greater");
  }
  if (!Number.isFinite(config.requestTimeoutMs) || config.requestTimeoutMs < 1) {
    throw new Error("requestTimeoutMs must be positive");
  }
  if (!Number.isInteger(config.minimumSamplesPerScenario) || config.minimumSamplesPerScenario < 1) {
    throw new Error("minimumSamplesPerScenario must be a positive integer");
  }
  if (!Array.isArray(config.scenarios)) {
    throw new Error("scenarios must be an array");
  }

  const nfrs = new Set();
  for (const scenario of config.scenarios) {
    if (!REQUIRED_SCENARIOS.includes(scenario.nfr) || nfrs.has(scenario.nfr)) {
      throw new Error(`Missing, unsupported, or duplicate scenario NFR: ${scenario.nfr}`);
    }
    nfrs.add(scenario.nfr);
    if (
      typeof scenario.name !== "string" ||
      !Number.isFinite(scenario.weight) ||
      scenario.weight < 0 ||
      !Number.isFinite(scenario.thresholdMs) ||
      scenario.thresholdMs <= 0 ||
      (scenario.latencyMetric !== undefined && !["p95", "max"].includes(scenario.latencyMetric)) ||
      typeof scenario.method !== "string" ||
      typeof scenario.path !== "string" ||
      !Array.isArray(scenario.expectedStatus) ||
      scenario.expectedStatus.length === 0
    ) {
      throw new Error(`Invalid scenario configuration for ${scenario.nfr}`);
    }
  }

  const missing = REQUIRED_SCENARIOS.filter((nfr) => !nfrs.has(nfr));
  if (missing.length > 0) {
    throw new Error(`Configuration is missing scenarios: ${missing.join(", ")}`);
  }
  if (!Number.isInteger(config.capacityTargetUsers) || config.capacityTargetUsers < 1) {
    throw new Error("capacityTargetUsers must be a positive integer");
  }
  if (!Number.isFinite(config.capacityMinimumDurationSeconds) || config.capacityMinimumDurationSeconds < 1) {
    throw new Error("capacityMinimumDurationSeconds must be at least 1");
  }
}

export function evaluateScenario(scenario, samples, failures, minimumSamples) {
  const p95Ms = percentile(samples, 0.95);
  const measuredMs = samples.length === 0
    ? null
    : scenario.latencyMetric === "max"
      ? Math.max(...samples)
      : p95Ms;
  const passed =
    samples.length >= minimumSamples &&
    failures === 0 &&
    measuredMs !== null &&
    measuredMs <= scenario.thresholdMs;

  return {
    status: passed ? "PASS" : "FAIL",
    latencyMetric: scenario.latencyMetric ?? "p95",
    thresholdMs: scenario.thresholdMs,
    measuredLatencyMs: measuredMs === null ? null : Number(measuredMs.toFixed(2)),
    measuredP95Ms: p95Ms === null ? null : Number(p95Ms.toFixed(2)),
    requests: samples.length,
    failures,
    minimumSamples,
  };
}

function scenarioEnabled(scenario, environment) {
  if (!scenario.enabledIfEnv) {
    return true;
  }

  return ["1", "true", "yes", "on"].includes(
    String(environment[scenario.enabledIfEnv] ?? "").toLowerCase(),
  );
}

function selectScenario(scenarios, random) {
  const totalWeight = scenarios.reduce((sum, scenario) => sum + scenario.weight, 0);
  let choice = random() * totalWeight;

  for (const scenario of scenarios) {
    choice -= scenario.weight;
    if (choice < 0) {
      return scenario;
    }
  }
  return scenarios[scenarios.length - 1];
}

function makeRandom(seed) {
  let value = seed >>> 0;
  return () => {
    value = (value * 1664525 + 1013904223) >>> 0;
    return value / 0x100000000;
  };
}

function fixtureContext(fixture, userIndex, iteration) {
  const bidAmount = Number(
    (Number(fixture.bidAmount) + Number(fixture.bidIncrement) * iteration).toFixed(2),
  );
  return {
    fixture,
    userIndex,
    iteration,
    uuid: crypto.randomUUID(),
    bidAmount: bidAmount.toFixed(2),
  };
}

async function runRequest({ scenario, fixture, userIndex, iteration, baseUrl, timeoutMs }) {
  const context = fixtureContext(fixture, userIndex, iteration);
  const path = renderTemplate(scenario.path, context);
  const url = new URL(path, baseUrl);
  const headers = renderTemplate(scenario.headers ?? {}, context);
  const body = scenario.body === undefined ? undefined : JSON.stringify(renderTemplate(scenario.body, context));
  if (body !== undefined && !Object.keys(headers).some((name) => name.toLowerCase() === "content-type")) {
    headers["Content-Type"] = "application/json";
  }

  const started = performance.now();
  const response = await fetch(url, {
    method: scenario.method,
    headers,
    body,
    signal: AbortSignal.timeout(timeoutMs),
    redirect: "manual",
  });
  let responseBytes = 0;
  if (response.body) {
    const reader = response.body.getReader();
    while (true) {
      const { done, value } = await reader.read();
      if (done) {
        break;
      }
      responseBytes += value.byteLength;
      if (scenario.maxResponseBytes !== undefined && responseBytes > scenario.maxResponseBytes) {
        await reader.cancel();
        break;
      }
    }
  }
  const elapsedMs = performance.now() - started;
  const withinSizeLimit =
    scenario.maxResponseBytes === undefined || responseBytes <= scenario.maxResponseBytes;

  return {
    elapsedMs,
    status: response.status,
    bytes: responseBytes,
    passed:
      scenario.expectedStatus.includes(response.status) &&
      withinSizeLimit,
    error: !scenario.expectedStatus.includes(response.status)
      ? `HTTP ${response.status}`
      : !withinSizeLimit
        ? `Response exceeded ${scenario.maxResponseBytes} bytes`
        : null,
  };
}

function summarize(scenario, result, minimumSamples) {
  if (!scenario) {
    return { status: "DEFERRED", reason: "Optional recommendation endpoint is disabled." };
  }
  return evaluateScenario(scenario, result.samples, result.failures, minimumSamples);
}

async function loadFixtures(options) {
  let fixtures;
  if (options.fixturesPath) {
    fixtures = JSON.parse(await readFile(options.fixturesPath, "utf8"));
  } else if (process.env.PERF_USER_FIXTURES_JSON) {
    fixtures = JSON.parse(process.env.PERF_USER_FIXTURES_JSON);
  } else if (process.env.PERF_USER_FIXTURES_URL) {
    const fixtureUrl = process.env.PERF_USER_FIXTURES_URL;
    const url = new URL(fixtureUrl);
    if (url.protocol !== "https:") {
      throw new Error("PERF_USER_FIXTURES_URL must use HTTPS");
    }
    const token = process.env.PERF_USER_FIXTURES_BEARER_TOKEN;
    if (!token) {
      throw new Error("PERF_USER_FIXTURES_BEARER_TOKEN is required with PERF_USER_FIXTURES_URL");
    }
    const response = await fetch(url, {
      headers: { Authorization: `Bearer ${token}` },
      signal: AbortSignal.timeout(10000),
    });
    if (!response.ok) {
      throw new Error(`Fixture service returned HTTP ${response.status}`);
    }
    fixtures = await response.json();
  } else {
    throw new Error("Provide --fixtures, PERF_USER_FIXTURES_JSON, or a protected HTTPS PERF_USER_FIXTURES_URL");
  }

  if (!Array.isArray(fixtures)) {
    throw new Error("User fixtures must be a JSON array");
  }
  for (const [index, fixture] of fixtures.entries()) {
    if (
      !fixture ||
      typeof fixture.accessToken !== "string" ||
      !fixture.accessToken ||
      typeof fixture.artworkId !== "string" ||
      !fixture.artworkId ||
      typeof fixture.auctionId !== "string" ||
      !fixture.auctionId ||
      !Number.isFinite(Number(fixture.bidAmount)) ||
      Number(fixture.bidAmount) <= 0 ||
      !Number.isFinite(Number(fixture.bidIncrement)) ||
      Number(fixture.bidIncrement) <= 0 ||
      typeof fixture.thumbnailUrl !== "string"
    ) {
      throw new Error(`Invalid required values in user fixture ${index + 1}`);
    }
    const thumbnailUrl = new URL(fixture.thumbnailUrl);
    if (thumbnailUrl.protocol !== "https:") {
      throw new Error(`Thumbnail URL in user fixture ${index + 1} must use HTTPS`);
    }
  }
  return fixtures;
}

function parseArguments(args) {
  const options = { selfTest: false };
  for (let index = 0; index < args.length; index += 1) {
    const argument = args[index];
    if (argument === "--self-test") {
      options.selfTest = true;
    } else if (["--config", "--fixtures", "--base-url", "--users", "--duration-seconds"].includes(argument)) {
      const value = args[index + 1];
      if (!value || value.startsWith("--")) {
        throw new Error(`${argument} requires a value`);
      }
      const key = {
        "--config": "configPath",
        "--fixtures": "fixturesPath",
        "--base-url": "baseUrl",
        "--users": "users",
        "--duration-seconds": "durationSeconds",
      }[argument];
      options[key] = ["users", "durationSeconds"].includes(key) ? Number(value) : value;
      index += 1;
    } else {
      throw new Error(`Unknown argument: ${argument}`);
    }
  }
  return options;
}

async function main(args) {
  const options = parseArguments(args);
  const configPath = options.configPath ?? new URL("./scenarios.json", import.meta.url);
  const config = JSON.parse(await readFile(configPath, "utf8"));
  validateConfiguration(config);

  if (options.selfTest) {
    const expectedNfrs = new Set(config.scenarios.map((scenario) => scenario.nfr));
    if (expectedNfrs.size !== REQUIRED_SCENARIOS.length) {
      throw new Error("Self-test found an invalid NFR scenario set");
    }
    console.log(`Harness self-test passed (${expectedNfrs.size} scenarios; no network requests).`);
    return;
  }

  const baseUrl = options.baseUrl ?? process.env.PERF_TARGET_URL;
  if (!baseUrl || !/^https?:\/\//i.test(baseUrl)) {
    throw new Error("Set PERF_TARGET_URL or pass --base-url with an http(s) URL");
  }
  const url = new URL(baseUrl);
  if (url.username || url.password) {
    throw new Error("Credentials must not be embedded in the target URL");
  }
  const loopbackHosts = new Set(["localhost", "127.0.0.1", "[::1]"]);
  if (url.protocol !== "https:" && !(url.protocol === "http:" && loopbackHosts.has(url.hostname))) {
    throw new Error("The target URL must use HTTPS; HTTP is allowed only for loopback smoke tests");
  }

  const users = options.users ?? config.virtualUsers;
  const durationSeconds = options.durationSeconds ?? config.durationSeconds;
  if (!Number.isInteger(users) || users < 1 || users > 10000) {
    throw new Error("users must be an integer between 1 and 10000");
  }
  if (!Number.isFinite(durationSeconds) || durationSeconds < 1) {
    throw new Error("duration-seconds must be at least 1");
  }

  const allScenarios = config.scenarios;
  const scenarios = allScenarios.filter((scenario) => scenarioEnabled(scenario, process.env));
  const fixtures = await loadFixtures(options);
  if (!Array.isArray(fixtures) || fixtures.length < users) {
    throw new Error(`Expected at least ${users} user fixtures; received ${Array.isArray(fixtures) ? fixtures.length : "non-array"}`);
  }
  if (scenarios.length === 0 || scenarios.every((scenario) => scenario.weight === 0)) {
    throw new Error("At least one enabled scenario must have a positive weight");
  }

  const results = new Map(
    scenarios.map((scenario) => [scenario.nfr, { scenario, samples: [], failures: 0, bytes: 0, failureReasons: {} }]),
  );
  const disabledScenarioWeight = allScenarios
    .filter((scenario) => !scenarioEnabled(scenario, process.env))
    .reduce((sum, scenario) => sum + scenario.weight, 0);
  const activeScenarios = scenarios.map((scenario) => ({
    ...scenario,
    weight: scenario.weight + (scenario.nfr === "NFR-P01" ? disabledScenarioWeight : 0),
  }));
  const startedAt = Date.now();
  const deadline = startedAt + durationSeconds * 1000;
  const minimumSamples = config.minimumSamplesPerScenario;
  let activeRequests = 0;
  let peakConcurrentRequests = 0;
  let usersWithRequests = 0;

  await Promise.all(
    Array.from({ length: users }, async (_unused, userIndex) => {
      const fixture = fixtures[userIndex];
      let iteration = 0;
      let userMadeRequest = false;
      const random = makeRandom(userIndex + 1);

      while (Date.now() < deadline) {
        const scenario = selectScenario(activeScenarios.filter((candidate) => candidate.weight > 0), random);
        const result = results.get(scenario.nfr);
        activeRequests += 1;
        peakConcurrentRequests = Math.max(peakConcurrentRequests, activeRequests);
        try {
          const requestResult = await runRequest({
            scenario,
            fixture,
            userIndex,
            iteration,
            baseUrl: url,
            timeoutMs: config.requestTimeoutMs,
          });
          result.samples.push(requestResult.elapsedMs);
          result.bytes += requestResult.bytes;
          if (!requestResult.passed) {
            result.failures += 1;
            result.failureReasons[requestResult.error] = (result.failureReasons[requestResult.error] ?? 0) + 1;
          }
          userMadeRequest = true;
        } catch (error) {
          result.failures += 1;
          const reason = error?.name === "TimeoutError" ? "Request timeout" : "Network or request error";
          result.failureReasons[reason] = (result.failureReasons[reason] ?? 0) + 1;
        } finally {
          activeRequests -= 1;
        }
        iteration += 1;
        if (config.thinkTimeMs > 0) {
          await new Promise((resolve) => setTimeout(resolve, config.thinkTimeMs));
        }
      }
      if (userMadeRequest) {
        usersWithRequests += 1;
      }
    }),
  );

  const elapsedSeconds = (Date.now() - startedAt) / 1000;
  const report = {};
  let allScenariosPassed = true;
  for (const nfr of REQUIRED_SCENARIOS) {
    const scenario = allScenarios.find((candidate) => candidate.nfr === nfr);
    if (nfr === "NFR-P05" && !scenarioEnabled(scenario, process.env)) {
      report[nfr] = summarize(null, null, minimumSamples);
      continue;
    }
    const result = results.get(nfr);
    const summary = summarize(scenario, result, minimumSamples);
    summary.name = scenario.name;
    summary.weightPercent = activeScenarios.find((candidate) => candidate.nfr === nfr).weight;
    summary.failureReasons = result.failureReasons;
    summary.responseBytes = result.bytes;
    report[nfr] = summary;
    allScenariosPassed &&= summary.status === "PASS";
  }

  const capacityPassed =
    users >= config.capacityTargetUsers &&
    elapsedSeconds >= config.capacityMinimumDurationSeconds &&
    usersWithRequests === users &&
    allScenariosPassed;
  report["NFR-P07"] = {
    status: capacityPassed ? "PASS" : "FAIL",
    targetUsers: config.capacityTargetUsers,
    virtualUsers: users,
    targetDurationSeconds: config.capacityMinimumDurationSeconds,
    measuredDurationSeconds: Number(elapsedSeconds.toFixed(2)),
    usersWithRequests,
    peakConcurrentRequests,
    reason: capacityPassed
      ? null
      : "Requires target user count and duration, a request from every user, and passing enabled scenario thresholds.",
  };

  console.log(JSON.stringify({
    target: url.origin,
    startedAt: new Date(startedAt).toISOString(),
    elapsedSeconds: Number(elapsedSeconds.toFixed(2)),
    thinkTimeMs: config.thinkTimeMs,
    readWriteMix: config.readWriteMix,
    nfrResults: report,
  }, null, 2));

  if (Object.values(report).some((result) => result.status === "FAIL")) {
    process.exitCode = 1;
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  main(process.argv.slice(2)).catch((error) => {
    console.error(`Performance harness failed: ${error.message}`);
    process.exitCode = 1;
  });
}
