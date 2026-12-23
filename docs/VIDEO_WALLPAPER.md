# Video Wallpaper

## Goal

Add an optional animated video background to the Lawnchair home screen without using Android's live-wallpaper service. The video is rendered by Lawnchair itself, so it is limited to Lawnchair and does not change the lock screen or other launchers.

## User-facing behavior

- Choose and manage the video inside the VideoWallpaperEngine companion app.
- Return to Lawnchair; the launcher discovers the saved video and renders it behind icons and widgets.
- Muted playback by default; no audio focus or audible playback.
- Loop continuously while the launcher home screen is visible.
- Fall back to the regular wallpaper when no video is selected or the engine is unavailable.

## Rendering design

1. Add a launcher-owned background view behind workspace content.
2. The companion app owns video selection, persisted URI permission, and Media3 playback.
3. Lawnchair binds to the companion service and passes a launcher-owned Surface over AIDL.
4. Tie playback to launcher visibility. Pause when the launcher is not visible and release the Surface when the launcher is destroyed.
5. Keep file access in the companion app through the Storage Access Framework. Do not request broad storage permissions.
6. Ensure the view does not consume touch events and all launcher content remains above it.

## Current alpha implementation

- Added an AIDL client contract under `lawnchair/aidl`.
- Added `VideoWallpaperController`, which binds explicitly to VideoWallpaperEngine, retrieves its selected URI, and attaches a launcher-owned `TextureView` Surface.
- Inserted the TextureView at child index zero in DragLayer.
- Wired binding and playback to LawnchairLauncher start, resume, pause, stop, and destroy callbacks.
- The companion app remains the only place where the user selects a video; no additional picker button is added to Lawnchair.

## Alpha limitations

This is an initial integration and has not yet been verified on a physical device. Service reconnection, decode-error reporting, and surface recreation need testing. If the companion app is missing or no video is selected, the normal wallpaper should remain visible.

## Test flow

1. Install VideoWallpaperEngine.
2. Open it and select a local video.
3. Set Lawnchair as the home app and return to the home screen.
4. Confirm the video appears behind icons and widgets, loops silently, and pauses when Lawnchair is no longer visible.
