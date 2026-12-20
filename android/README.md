# Agent Hub for Android

A thin native shell for the [discord-agent-hub](https://github.com/jewzaam-labs/discord-agent-hub) board: the board in a WebView with its own launcher icon, plus a foreground service that holds the hub's event stream open and raises a notification for every thread with new messages or a waiting question. Tapping a notification opens that thread. Java, no libraries (framework only).

## How it works

- First start asks for the board URL (https only). The board loads in a WebView; sign in there as in a browser.
- `ConnectionService` reads `GET /api/events` with the WebView's sign-in cookie and diffs each `state` event (`Notices.java`, the twin of the board's `host.js`): a thread whose unread count rose, or that started asking, notifies; a thread that becomes read loses its notification. While the app is on screen the service stays quiet (the board marks threads read itself).
- Links to other sites open in the browser; voice recording and file upload work through the WebView.
- The network security config also trusts certificates the user installed, so the hub's private CA works once installed on the phone. HTTPS only.
- The phone must trust the board's certificate: install the hub's `ca.crt` (Settings > Security > Encryption & credentials > Install a certificate > CA certificate), unless the board uses a publicly trusted certificate such as one from `tailscale cert`. An untrusted certificate shows a message on the setup screen.

## Build

Needs JDK 17, the Android SDK (platform 36, build-tools 36.1.0) and Gradle 9.x. Set `ANDROID_HOME` (or `android/local.properties` with `sdk.dir`).

```bash
make android-test      # unit tests and lint
make android-install   # signed release APK (see below)
```

A release APK is signed when `AGENTHUB_KEYSTORE` (path) and `AGENTHUB_KEYSTORE_PASSWORD` are set (key alias `agenthub`); keep the keystore out of the repository. The `android` workflow builds it in GitHub Actions: every push to main and every pull request that touches `android/` runs tests and lint and uploads the APK as an artifact; pushing a tag `android-v<version>` publishes a signed APK as a GitHub release. Signing needs two repository secrets, `AGENTHUB_KEYSTORE_B64` (the keystore, base64) and `AGENTHUB_KEYSTORE_PASSWORD`; without them (and on fork pull requests) the APK is unsigned and cannot be installed.

Install the APK by copying it to the phone and opening it (allow installs from that source once). The phone needs Tailscale to reach the board.

## Limits

- Android may suspend the connection in Doze when the screen is off for a long time. Exempt the app from battery optimization (Settings > Apps > Agent Hub > Battery > Unrestricted) for reliable notifications.
- Notifications are not validated on a device yet; the first run showed the board working.
- No badge counts; the ongoing "Connected, N unread" notification shows the total.
