# Video Wallpaper

## Goal

Show a looping, muted video behind the LawnModded home screen while keeping Android's own wallpaper surface visually matched for system UI such as Recents.

## User-facing behavior

- Choose a local video from Special Features > Video Wallpaper.
- LawnModded extracts the first available video frame and applies it as the Android home-screen wallpaper.
- LawnModded continues rendering the selected video behind launcher icons and widgets.
- When LawnModded is not visible, its video layer pauses and Android can show the static snapshot behind Recents.
- Changing the selected video refreshes the snapshot. Removing the video stops launcher playback; the last applied system snapshot remains until the user changes the wallpaper.

## Rendering design

1. The user selects a video through Android's Storage Access Framework.
2. LawnModded retains the document URI read permission where supported.
3. A MediaMetadataRetriever extracts the first available sync frame off the main thread.
4. WallpaperManager applies that frame to the system home-screen wallpaper only (not the lock screen).
5. The existing in-process Media3 player renders the moving video behind the launcher UI and pauses when the launcher loses foreground visibility.

## Limitations

- Applying the snapshot replaces the previous Android home-screen wallpaper. The lock-screen wallpaper is not changed.
- Some document providers may not grant persistent access or may not support frame extraction. In that case the video can remain selected, but the snapshot update reports failure.
- This does not provide custom Recents; it uses Android's own wallpaper surface.
