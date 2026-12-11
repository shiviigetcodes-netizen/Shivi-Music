# Daily Shivi Music notifications

The app uses Firebase Cloud Messaging (FCM) topic broadcasts so the developer
can publish messages without rebuilding the app. It supports manual Firebase
Console campaigns and an optional scheduled Cloud Function. No server key or
service-account credential is stored in the app or repository.

## One-time Firebase setup

1. Sign in at [Firebase Console](https://console.firebase.google.com/) and
   create a Firebase project.
2. Register an Android app with package ID **`com.opentune`**. This checkout
   retains that application ID for compatibility with existing installs.
3. Download its `google-services.json` and put it at
   `app/google-services.json` in this repository. The app applies the Google
   Services Gradle plugin when this file is present; without it, builds remain
   possible but FCM is not configured.
4. Build and install the configured app. It subscribes to topic
   **`shivi_music_daily`** by default. Users can unsubscribe in
   **Settings › About › Notifications**.

The Firebase Android config contains project identifiers, not a server
credential. Do not put an Admin SDK service-account key or FCM HTTP v1 private
key in the app or repository. Manual sends from Firebase Console do not need
either key.

## Send a message manually

For each day's different message:

1. Open Firebase Console → **Messaging** (or **Engage → Messaging**) and
   create a notification campaign.
2. Enter the notification title and message body.
3. Select the FCM topic **`shivi_music_daily`** as the target.
4. Choose **Send now** or schedule that one campaign, review, and publish.

Create a new campaign for each day's message. Console scheduling is not a
recurring daily job for changing text. A broad topic is intended for public
announcements; never include private or user-specific information. Topic
delivery is best-effort, not an exact-time guarantee.

Android 13 and later require users to grant notification permission. The
app's existing onboarding may request it for release alerts; users can also
grant it from the daily-messages setting. If permission is denied, the app
does not display messages. Devices without Google Play services generally
cannot receive FCM messages. Background notification payloads are displayed
by Android; while the app is open, its Firebase service displays the message
and tapping it opens the app's main screen.

## Automatically send a different message each day

The optional scheduled sender reads its content and schedule from Firestore,
so changing messages does not require an Android app rebuild. It checks once
per minute and uses a Firestore transaction to claim at most one send per
local calendar date. A delivery record is retained in
`dailyNotificationDeliveries`. FCM and Cloud Scheduler are best-effort, so
delivery can be delayed; the date claim favors avoiding duplicates over
retrying an ambiguous send.

### One-time cloud setup

1. Enable the **Blaze** billing plan for the Firebase project and create a
   Firestore database. Scheduled Functions require billing because Cloud
   Scheduler is used; charges may apply beyond the current no-cost quotas.
2. Choose a Firestore location. The function is configured for `asia-south1`;
   use that location or change the function region before deployment to match
   your database and users. Database location cannot be changed after creation.
3. From the repository root, authenticate the Firebase CLI and deploy:

   ```sh
   npx firebase-tools login
   npx firebase-tools deploy --only functions:sendDailyMessage,firestore:rules --project shivi-music
   ```

   The Admin SDK uses the function's Google-managed runtime identity. Do not
   create or upload a service-account key. The deployed Firestore rules deny
   client access; the scheduled function uses Admin access and the owner can
   still manage config in Firebase Console.
4. In Firebase Console → **Firestore Database → Data**, create document
   `dailyNotificationSettings/current` with fields like:

   ```json
   {
     "enabled": true,
     "time": "09:00",
     "timeZone": "Asia/Kolkata",
     "messages": [
       { "title": "Today's recommendation", "body": "Discover something new." },
       { "title": "Shivi Music", "body": "Your daily dose of music is here." },
       { "title": "Shivi Music", "body": "Time to revisit your favourite tracks." },
       { "title": "Shivi Music", "body": "A new day, a new soundtrack." }
     ]
   }
   ```

   Use a valid IANA timezone and 24-hour `HH:mm` time. The function rotates
   through `messages` by local date, then repeats the list. Edit the array at
   any time to change future content without rebuilding the app. Alternatively,
   set `title` and `body` instead of `messages` for one repeated message.
5. Install a configured app build on devices and grant notification permission.
   The app subscribes to `shivi_music_daily`; check the Function logs and
   `dailyNotificationDeliveries` for each scheduled send.

The function is implemented in this repository but is **not deployed by this
code change**. Deployment requires an authenticated Firebase CLI session, the
Blaze plan, and a Firestore database. Manual campaigns continue to work
independently.

The Firebase Console project and Android registration must stay available.
This project remains `com.opentune` and its release signing/update channel
has not been changed by adding FCM.
