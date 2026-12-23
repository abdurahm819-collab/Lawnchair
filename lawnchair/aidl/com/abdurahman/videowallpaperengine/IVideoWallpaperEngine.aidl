package com.abdurahman.videowallpaperengine;

import android.view.Surface;

interface IVideoWallpaperEngine {
    void attachSurface(in Surface surface);
    void clearSurface();
    void setVideoUri(String uri);
    void setPlaybackEnabled(boolean enabled);
    String getSelectedUri();
}
