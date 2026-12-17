# discord-agent-hub-app

Windows desktop shell for the [discord-agent-hub](https://github.com/jewzaam-labs/discord-agent-hub) board: its own window and taskbar entry, a tray icon with an unread badge, and toast notifications.

## Overview

A WinForms host around WebView2 (Evergreen runtime, shipped with Edge) that loads the board URL. The board reports what you have not seen; the app shows it:

- Tray icon: blue disc with the unread count, red with the count when an agent waits for an answer. Left click shows or hides the window. The window title also carries the count.
- Toast (tray balloon, shown as a Windows notification) for each new unread message in a thread you are not reading and for each new question. Clicking it opens that thread. A thread you have open in the visible window never toasts.
- The close button hides to the tray; Quit is in the tray menu. A second launch brings the running window forward.
- Tray menu "Start with Windows" adds or removes an `HKCU\...\Run` entry (off by default).
- Navigation is limited to the board origin; other links open in the default browser, and only messages from the board origin are accepted.

Needs [discord-agent-hub](https://github.com/jewzaam-labs/discord-agent-hub) with the `host.js` board bridge. In a plain browser the bridge does nothing.

## Installation

Requires .NET 10 SDK and the WebView2 runtime.

```bash
make publish    # publish/DiscordAgentHubApp.exe (framework-dependent, needs the .NET 10 desktop runtime)
```

## Usage

The board URL is, in order: `--url <url>`, `"url"` in `%APPDATA%\discord-agent-hub-app\config.json`, or `board.origin` of the hub's own `%APPDATA%\discord-agent-hub\config.json` (when the hub runs on the same machine). Only `https`, or `http` on loopback.

```bash
DiscordAgentHubApp.exe [--url https://hub.example:8443]
```

The sign-in session and WebView2 profile live in `%LOCALAPPDATA%\discord-agent-hub-app\webview`. The device needs the hub's CA certificate trusted, as for a browser.

## Development

```bash
make help    # targets
make check   # locked build (warnings are errors) and logic tests
```

Pure logic (message parsing, origin check, URL resolution, toast text) is in `src/Logic.cs` and tested by the dependency-free console project in `tests/`. UI code (`MainForm.cs`, `Badge.cs`) is verified by running the app against the hub's `testkit/dev-main.ts`.

## Limits

Toasts use the tray balloon API, so they appear under the app's name and only one shows at a time (several new threads in one update become one summary). No taskbar overlay badge.
