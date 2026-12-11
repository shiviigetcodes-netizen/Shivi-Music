"use strict";

const { initializeApp } = require("firebase-admin/app");
const { FieldValue, getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { logger } = require("firebase-functions");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { configuredMessage, localClock } = require("./daily-message-utils");

initializeApp();

const REGION = "asia-south1";
const SETTINGS_PATH = "dailyNotificationSettings/current";
const DELIVERY_COLLECTION = "dailyNotificationDeliveries";
const TOPIC = "shivi_music_daily";

exports.sendDailyMessage = onSchedule(
  {
    schedule: "* * * * *",
    timeZone: "Etc/UTC",
    region: REGION,
    maxInstances: 1,
  },
  async () => {
    const db = getFirestore();
    const settingsSnapshot = await db.doc(SETTINGS_PATH).get();
    if (!settingsSnapshot.exists) {
      logger.info("Daily notification settings are not configured");
      return;
    }

    const settings = settingsSnapshot.data();
    if (settings.enabled !== true) return;
    if (typeof settings.timeZone !== "string" || typeof settings.time !== "string" ||
        !/^(?:[01]\d|2[0-3]):[0-5]\d$/.test(settings.time)) {
      logger.error("Daily notification time or timeZone is invalid");
      return;
    }

    let clock;
    try {
      clock = localClock(new Date(), settings.timeZone);
    } catch (error) {
      logger.error("Daily notification timeZone is invalid", error);
      return;
    }
    if (clock.time !== settings.time) return;

    const deliveryRef = db.collection(DELIVERY_COLLECTION).doc(clock.date);
    const claimed = await db.runTransaction(async (transaction) => {
      const delivery = await transaction.get(deliveryRef);
      if (delivery.exists) return false;
      transaction.create(deliveryRef, {
        date: clock.date,
        timeZone: settings.timeZone,
        scheduledTime: settings.time,
        status: "sending",
        claimedAt: FieldValue.serverTimestamp(),
      });
      return true;
    });
    if (!claimed) return;

    try {
      const message = configuredMessage(settings, clock.date);
      const messageId = await getMessaging().send({
        topic: TOPIC,
        notification: message,
        android: {
          priority: "high",
          notification: { channelId: "daily-messages" },
        },
        data: { delivery_date: clock.date },
      });
      await deliveryRef.update({
        status: "sent",
        messageId,
        sentAt: FieldValue.serverTimestamp(),
      });
      logger.info("Daily Shivi Music message sent", { date: clock.date, messageId });
    } catch (error) {
      await deliveryRef.update({
        status: "failed",
        failedAt: FieldValue.serverTimestamp(),
        error: String(error).slice(0, 500),
      });
      logger.error("Daily Shivi Music message failed; delivery claim prevents duplicates", error);
      throw error;
    }
  },
);
