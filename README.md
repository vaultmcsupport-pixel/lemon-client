# 🍋 Lemon Client

A Minecraft launcher. Sign in with Microsoft, pick a version, hit **PLAY**.

Lemon Client downloads the game files and the right Java version for you
(Java 8 / 17 / 21 / 25 from Eclipse Temurin), so you don't need anything else installed.

## Run it

```bash
npm install
npm start
```

## Build an installer / exe

```bash
npm run dist:win     # Windows: installer + portable .exe in dist/
npm run dist:mac     # macOS .dmg (build on a Mac)
npm run dist:linux   # Linux AppImage
```

## Where things live

| What | Where |
|---|---|
| Main process (login, launching) | `src/main.js` |
| Java auto-download | `src/java.js` |
| Settings file | `src/store.js` → `<userData>/settings.json` |
| UI | `src/renderer/` (`index.html`, `style.css`, `app.js`) |
| Game files (default) | `<userData>/minecraft` (change it in Settings) |

`<userData>` is `%APPDATA%\Lemon Client` on Windows, `~/Library/Application Support/Lemon Client` on macOS,
and `~/.config/Lemon Client` on Linux.

## Built on

- [Electron](https://www.electronjs.org/)
- [minecraft-launcher-core](https://github.com/Pierce01/MinecraftLauncher-core): downloads and launches the game
- [msmc](https://github.com/Hanro50/MSMC): Microsoft / Xbox sign-in

## Ideas for later

- Mod loaders (Fabric / Forge / Quilt)
- Modrinth mod browser and installs
- Several instances or profiles
- Several accounts
- News feed and skins
