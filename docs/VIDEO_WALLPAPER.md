# Video Wallpaper

## Goal

Add an optional animated video background to the Lawnchair home screen without using Android's live-wallpaper service. The video is rendered by Lawnchair itself, so it is limited to Lawnchair and does not change the lock screen or other launchers.

## Repository baseline

This fork currently tracks the `14-dev` branch (Launcher3 / Android 14). Keep the first implementation compatible with the existing branch rather than rebasing to a different Lawnchair generation as part of this feature.

## User-facing behavior

- A Video Wallpaper entry in Home Screen settings.
- A system document picker for selecting a local video; persist the returned URI permission.
- Enable/disable playback and clear the selected video.
- Muted playback by default; no audio focus or audible playback.
- Center-crop by default, with a future fit/fill option.
- Loop continuously while the launcher home screen is visible.

## Rendering design

1. Add a dedicated background view owned by the launcher, placed behind the workspace content and above the normal wallpaper/background surface.
2. Use AndroidX Media3 ExoPlayer with a video-only, muted configuration.
3. Keep the player lifecycle tied to launcher visibility and activity lifecycle. Pause when the launcher is not visible, when the screen turns off, or when the app enters a non-home state where the background should not be shown. Release the player when the launcher is destroyed.
4. Keep file access through the Storage Access Framework URI. Do not request broad storage permissions.
5. Keep all player creation, decoding, and file access out of the UI thread where the library permits it. Ensure the view does not consume touch events.
6. If the URI becomes unavailable or decoding fails, fall back to the regular static wallpaper without crashing the launcher.

## Performance and safety constraints

- Video wallpaper is opt-in and disabled by default.
- Never run playback in the background or on the lock screen.
- Do not play audio.
- Avoid decoding when the launcher is covered or the screen is off.
- Do not retain decoded video frames or bitmaps in application-level caches.
- Test on low-memory devices and with large/high-resolution videos; expose a sensible resolution/decoder fallback if needed.
- Ensure icons, folders, widgets, gestures, drag-and-drop, and workspace page transitions remain interactive and visually above the video.

## Current implementation

- Added an AIDL client contract under `lawnchair/aidl` matching the companion service interface.
- Added `VideoWallpaperController`, which binds explicitly to VideoWallpaperEngine, retrieves its selected URI, and attaches a launcher-owned `TextureView` Surface.
- The TextureView is inserted at child index zero in DragLayer. Launcher icons, widgets, folders, and touch targets remain normal DragLayer children above it; the TextureView itself is not clickable.
- Wired binding and playback enable/disable to the LawnchairLauncher start, resume, pause, stop, and destroy lifecycle.
- Playback is requested only while the launcher is started/resumed and the video Surface is valid.

## Remaining work

1. Add a dedicated Video Wallpaper settings entry and a convenient way to open the companion app's video picker.
2. Add user-controlled enable/disable and clear-selection behavior.
3. Improve service reconnection, decode-error fallback, and surface recreation handling.
4. Verify the actual companion package/signing/install flow and URI access on device.
5. Build the GitHub debug flavor and test on Android 15 before calling the feature complete.

To select a video with the current scaffold, install VideoWallpaperEngine, open its app, and choose a video. Return to Lawnchair; its controller should discover the saved URI and attach the playback Surface when the launcher resumes. This first integration is not yet device-verified.
