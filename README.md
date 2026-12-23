<div align="center">

# LawnModded

### A customised build of Lawnchair Launcher 14

A community-made modification of [Lawnchair](https://github.com/LawnchairLauncher/lawnchair), built to explore extra launcher features and make room for ideas beyond the original experience.

[![Based on Lawnchair 14](https://img.shields.io/badge/Based%20on-Lawnchair%2014-8bcf75?style=for-the-badge)](https://github.com/LawnchairLauncher/lawnchair)
[![Android](https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://www.android.com/)
[![Status](https://img.shields.io/badge/Status-Development-orange?style=for-the-badge)](#project-status)

</div>

---

## About

**LawnModded** is a modified version of Lawnchair Launcher. It keeps Lawnchair as its foundation while introducing our own changes, experiments, and custom features.

This project is independently maintained and is not an official Lawnchair release.

## What's different?

- **Special Features** — a dedicated section in the main settings screen for additional and experimental options.
- **Custom development** — a place to test launcher modifications without changing the upstream Lawnchair project.
- **Video wallpaper integration** — in development; the goal is to make video wallpaper playback a built-in Lawnchair feature, without a separate companion app or root access.

Features listed as in development are not necessarily available in a released APK.

## Project status

LawnModded is currently under active development. Builds may contain unfinished features or bugs and should be treated as development builds until a stable release is announced.

No stable release is being advertised yet.

## Building

This project follows the Lawnchair 14 codebase and uses its Gradle build system.

1. Clone the repository with its submodules:

   ```bash
   git clone --recursive https://github.com/abdurahm819-collab/lawnmodded.git
   cd lawnmodded
   ```

2. Check the available Gradle tasks:

   ```bash
   ./gradlew tasks
   ```

3. Build using the appropriate Lawnchair build variant configured in the project.

If submodule-related errors occur, initialise the submodules:

```bash
git submodule update --init --recursive
```

## Credits and upstream

LawnModded is based on **[Lawnchair Launcher](https://github.com/LawnchairLauncher/lawnchair)** and its Launcher3 foundations.

All original Lawnchair contributors retain credit for their work. Please see the repository's [LICENSE](LICENSE) and upstream project for licensing and attribution details.

## Disclaimer

LawnModded is an independent modification. It is not affiliated with, endorsed by, or an official distribution of the Lawnchair project.

---

<div align="center">

**LawnModded — Lawnchair, with our own modifications.**

</div>
