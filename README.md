# discord-agent-hub-app

Android app for the [discord-agent-hub](https://github.com/jewzaam-labs/discord-agent-hub) board: the board in a WebView plus a foreground service that raises a notification for each thread with new messages or a waiting question.

Needs [discord-agent-hub](https://github.com/jewzaam-labs/discord-agent-hub) with the `host.js` board bridge. In a plain browser the bridge does nothing.

Setup, build, signing and limits: [android/README.md](android/README.md).

## Development

```bash
make help            # targets
make check           # Android unit tests and lint (needs JDK 17 and the Android SDK)
make android-install # release APK
```
