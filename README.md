<div align="center">

# LawnModded

### A modified version of Lawnchair Launcher 14

**The familiar Lawnchair experience, with our own changes and experiments.**

[![Based on Lawnchair 14](https://img.shields.io/badge/BASE-LAWNCHAIR%2014-8bcf75?style=for-the-badge)](https://github.com/LawnchairLauncher/lawnchair)
[![Android](https://img.shields.io/badge/PLATFORM-ANDROID-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://www.android.com/)
[![Development](https://img.shields.io/badge/STATUS-IN%20DEVELOPMENT-orange?style=for-the-badge)](#project-status)

</div>

---

## About LawnModded

LawnModded is an independently maintained, modified version of **[Lawnchair Launcher](https://github.com/LawnchairLauncher/lawnchair)**.

It uses Lawnchair 14 as its foundation and adds custom changes, experimental options, and features developed specifically for this fork. The goal is to preserve the familiar Lawnchair experience while exploring useful additions.

## What we're working on

- **Special Features** — a dedicated section in Settings for extra launcher options and experiments.
- **Custom launcher modifications** — improvements and changes maintained separately from upstream Lawnchair.
- **Built-in video wallpaper** — planned integration to let users select and play video wallpapers directly inside Lawnchair, without a separate companion app or root access.

Some features are still being developed and may not be available in current builds.

## Project status

<blockquote>
  LawnModded is a work in progress. Development builds may contain bugs, incomplete features, or unexpected behaviour. A build will only be called stable after testing.
</blockquote>

## Screenshots

Screenshots of LawnModded features will be added as the modified interface develops.

## Build from source

Clone this repository and its submodules:

```bash
git clone --recursive https://github.com/abdurahm819-collab/lawnmodded.git
cd lawnmodded
```

Build the Lawnchair debug variant using the Gradle tasks configured in the project. To see available tasks:

```bash
./gradlew tasks
```

If submodule-related errors occur, initialise them with:

```bash
git submodule update --init --recursive
```

## Credits

LawnModded is based on **[Lawnchair](https://github.com/LawnchairLauncher/lawnchair)**, an open-source Android launcher built on Android's Launcher3 codebase.

Thank you to the original Lawnchair developers and contributors whose work makes this project possible. Please review the repository's [LICENSE](LICENSE) for licensing terms and attribution.

## Disclaimer

LawnModded is an independent community modification. It is not an official Lawnchair release and is not affiliated with or endorsed by the original Lawnchair project.

---

<div align="center">

**LawnModded · Lawnchair, modified.**

</div>
