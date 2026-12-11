"use strict";

function localClock(date, timeZone) {
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  }).formatToParts(date);
  const values = Object.fromEntries(parts.map(({ type, value }) => [type, value]));
  return {
    date: `${values.year}-${values.month}-${values.day}`,
    time: `${values.hour}:${values.minute}`,
  };
}

function configuredMessage(settings, date) {
  if (Array.isArray(settings.messages) && settings.messages.length > 0) {
    const day = Math.floor(Date.parse(`${date}T00:00:00Z`) / 86_400_000);
    const message = settings.messages[((day % settings.messages.length) + settings.messages.length) % settings.messages.length];
    if (typeof message?.title === "string" && message.title.trim() &&
        typeof message?.body === "string" && message.body.trim()) {
      return { title: message.title.trim(), body: message.body.trim() };
    }
    throw new Error("Every configured daily message must have a non-empty title and body");
  }

  if (typeof settings.title === "string" && settings.title.trim() &&
      typeof settings.body === "string" && settings.body.trim()) {
    return { title: settings.title.trim(), body: settings.body.trim() };
  }
  throw new Error("Configure either a messages array or non-empty title and body fields");
}

module.exports = { configuredMessage, localClock };
