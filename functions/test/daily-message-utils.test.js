"use strict";

const assert = require("node:assert/strict");
const test = require("node:test");
const { configuredMessage, localClock } = require("../daily-message-utils");

test("local clock follows the configured time zone, including date rollover", () => {
  assert.deepEqual(
    localClock(new Date("2026-12-11T03:30:00Z"), "Asia/Kolkata"),
    { date: "2026-12-11", time: "09:00" },
  );
  assert.deepEqual(
    localClock(new Date("2026-12-11T23:30:00Z"), "Asia/Kolkata"),
    { date: "2026-12-12", time: "05:00" },
  );
});

test("message rotation is deterministic by local calendar date", () => {
  const settings = { messages: [
    { title: "Day A", body: "First" },
    { title: "Day B", body: "Second" },
  ] };
  assert.deepEqual(configuredMessage(settings, "2026-12-11"), configuredMessage(settings, "2026-12-13"));
  assert.notDeepEqual(configuredMessage(settings, "2026-12-11"), configuredMessage(settings, "2026-12-12"));
});

test("invalid configured message content fails explicitly", () => {
  assert.throws(() => configuredMessage({ messages: [{ title: "No body" }] }, "2026-12-11"));
  assert.throws(() => configuredMessage({}, "2026-12-11"));
});
