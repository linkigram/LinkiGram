/*
 *  Copyright 2016 The WebRTC project authors. All Rights Reserved.
 *
 *  Use of this source code is governed by a BSD-style license
 *  that can be found in the LICENSE file in the root of the source
 *  tree. An additional intellectual property rights grant can be found
 *  in the file PATENTS.  All contributing project authors may
 *  be found in the AUTHORS file in the root of the source tree.
 */

package org.webrtc;

import android.annotation.TargetApi;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import androidx.annotation.Nullable;
import android.view.Surface;

import org.telegram.messenger.FileLog;

/**
 * An implementation of VideoCapturer to capture the screen content as a video stream.
 * Capturing is done by {@code MediaProjection} on a {@code SurfaceTexture}. We interact with this
 * {@code SurfaceTexture} using a {@code SurfaceTextureHelper}.
 * The {@code SurfaceTextureHelper} is created by the native code and passed to this capturer in
 * {@code VideoCapturer.initialize()}. On receiving a new frame, this capturer passes it
 * as a texture to the native code via {@code CapturerObserver.onFrameCaptured()}. This takes
 * place on the HandlerThread of the given {@code SurfaceTextureHelper}. When done with each frame,
 * the native code returns the buffer to the  {@code SurfaceTextureHelper} to be used for new
 * frames. At any time, at most one frame is being processed.
 *
 * @note This class is only supported on Android Lollipop and above.
 */
@TargetApi(21)
public class ScreenCapturerAndroid implements VideoCapturer, VideoSink {
  private static final int DISPLAY_FLAGS =
      DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION;
  // DPI for VirtualDisplay, does not seem to matter for us.
  private static final int VIRTUAL_DISPLAY_DPI = 400;

  @Nullable private Intent mediaProjectionPermissionResultData;
  private final MediaProjection.Callback mediaProjectionCallback;

  private int width;
  private int height;
  @Nullable private VirtualDisplay virtualDisplay;
  @Nullable private Surface captureSurface;
  private boolean captureStarted;
  @Nullable private SurfaceTextureHelper surfaceTextureHelper;
  @Nullable private CapturerObserver capturerObserver;
  private long numCapturedFrames;
  @Nullable private volatile MediaProjection mediaProjection;
  private boolean isDisposed;
  @Nullable private MediaProjectionManager mediaProjectionManager;

  /**
   * Constructs a new Screen Capturer.
   *
   * @param mediaProjectionPermissionResultData the result data of MediaProjection permission
   *     activity; the calling app must validate that result code is Activity.RESULT_OK before
   *     calling this method.
   * @param mediaProjectionCallback MediaProjection callback to implement application specific
   *     logic in events such as when the user revokes a previously granted capture permission.
   **/
  public ScreenCapturerAndroid(Intent mediaProjectionPermissionResultData,
                               MediaProjection.Callback mediaProjectionCallback) {
    this.mediaProjectionPermissionResultData = mediaProjectionPermissionResultData;
    this.mediaProjectionCallback = mediaProjectionCallback;
  }

  private void checkNotDisposed() {
    if (isDisposed) {
      throw new RuntimeException("capturer is disposed.");
    }
  }

  @Nullable
  public MediaProjection getMediaProjection() {
    return mediaProjection;
  }

  @Override
  // TODO(bugs.webrtc.org/8491): Remove NoSynchronizedMethodCheck suppression.
  @SuppressWarnings("NoSynchronizedMethodCheck")
  public synchronized void initialize(final SurfaceTextureHelper surfaceTextureHelper,
                                      final Context applicationContext, final CapturerObserver capturerObserver) {
    checkNotDisposed();

    if (capturerObserver == null) {
      throw new RuntimeException("capturerObserver not set.");
    }
    this.capturerObserver = capturerObserver;

    if (surfaceTextureHelper == null) {
      throw new RuntimeException("surfaceTextureHelper not set.");
    }
    this.surfaceTextureHelper = surfaceTextureHelper;

    mediaProjectionManager = (MediaProjectionManager) applicationContext.getSystemService(
        Context.MEDIA_PROJECTION_SERVICE);
  }

  @Override
  // TODO(bugs.webrtc.org/8491): Remove NoSynchronizedMethodCheck suppression.
  @SuppressWarnings("NoSynchronizedMethodCheck")
  public synchronized void startCapture(
      final int width, final int height, final int ignoredFramerate) {
    if (mediaProjection != null || isDisposed) {
      return;
    }
    Intent permission = mediaProjectionPermissionResultData;
    mediaProjectionPermissionResultData = null;
    try {
      if (permission == null || mediaProjectionManager == null) {
        throw new IllegalStateException("Screen capture requires a new consent result");
      }
      this.width = width;
      this.height = height;
      mediaProjection = mediaProjectionManager.getMediaProjection(Activity.RESULT_OK, permission);
      if (mediaProjection == null) {
        throw new IllegalStateException("MediaProjection unavailable");
      }
      mediaProjection.registerCallback(mediaProjectionCallback, surfaceTextureHelper.getHandler());
      createVirtualDisplay();
      surfaceTextureHelper.startListening(ScreenCapturerAndroid.this);
      captureStarted = true;
      capturerObserver.onCapturerStarted(true);
    } catch (RuntimeException error) {
      FileLog.e(error);
      try {
        if (!captureStarted && capturerObserver != null) capturerObserver.onCapturerStarted(false);
      } finally {
        try {
          stopCapture();
        } catch (RuntimeException cleanupError) {
          FileLog.e(cleanupError);
        }
        mediaProjectionCallback.onStop();
      }
    }
  }

  @Override
  // TODO(bugs.webrtc.org/8491): Remove NoSynchronizedMethodCheck suppression.
  @SuppressWarnings("NoSynchronizedMethodCheck")
  public synchronized void stopCapture() {
    mediaProjectionPermissionResultData = null;
    if (surfaceTextureHelper == null || mediaProjection == null && !captureStarted) {
      return;
    }
    ThreadUtils.invokeAtFrontUninterruptibly(surfaceTextureHelper.getHandler(), () -> {
      try {
        if (captureStarted) {
          captureStarted = false;
          surfaceTextureHelper.stopListening();
          capturerObserver.onCapturerStopped();
        }
      } finally {
        releaseVirtualDisplay();
        if (mediaProjection != null) {
          MediaProjection projection = mediaProjection;
          mediaProjection = null;
          projection.unregisterCallback(mediaProjectionCallback);
          projection.stop();
        }
      }
    });
  }

  @Override
  // TODO(bugs.webrtc.org/8491): Remove NoSynchronizedMethodCheck suppression.
  @SuppressWarnings("NoSynchronizedMethodCheck")
  public synchronized void dispose() {
    stopCapture();
    isDisposed = true;
  }

  /**
   * Changes output video format. This method can be used to scale the output
   * video, or to change orientation when the captured screen is rotated for example.
   *
   * @param width new output video width
   * @param height new output video height
   * @param ignoredFramerate ignored
   */
  @Override
  // TODO(bugs.webrtc.org/8491): Remove NoSynchronizedMethodCheck suppression.
  @SuppressWarnings("NoSynchronizedMethodCheck")
  public synchronized void changeCaptureFormat(
      final int width, final int height, final int ignoredFramerate) {
    if (isDisposed || virtualDisplay == null || this.width == width && this.height == height) {
      return;
    }
    this.width = width;
    this.height = height;

    // Create a new virtual display on the surfaceTextureHelper thread to avoid interference
    // with frame processing, which happens on the same thread (we serialize events by running
    // them on the same thread).
    ThreadUtils.invokeAtFrontUninterruptibly(surfaceTextureHelper.getHandler(), () -> {
      if (virtualDisplay == null) {
        return;
      }
      // Since Android 14 a MediaProjection allows only one createVirtualDisplay() call and
      // re-creating it stops the projection, so resize the existing display instead
      // (before Android 12 resizing can scale the captured screen incorrectly).
      try {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
          releaseVirtualDisplay();
          createVirtualDisplay();
        } else {
          surfaceTextureHelper.setTextureSize(width, height);
          virtualDisplay.resize(width, height, VIRTUAL_DISPLAY_DPI);
          Surface replacement = new Surface(surfaceTextureHelper.getSurfaceTexture());
          try {
            virtualDisplay.setSurface(replacement);
          } catch (RuntimeException error) {
            replacement.release();
            throw error;
          }
          captureSurface.release();
          captureSurface = replacement;
        }
      } catch (RuntimeException error) {
        FileLog.e(error);
        mediaProjectionCallback.onStop();
      }
    });
  }

  private void createVirtualDisplay() {
    surfaceTextureHelper.setTextureSize(width, height);
    captureSurface = new Surface(surfaceTextureHelper.getSurfaceTexture());
    virtualDisplay = mediaProjection.createVirtualDisplay("WebRTC_ScreenCapture", width, height,
        VIRTUAL_DISPLAY_DPI, DISPLAY_FLAGS, captureSurface, null, null);
    if (virtualDisplay == null) {
      throw new IllegalStateException("Unable to create the screen capture display");
    }
  }

  private void releaseVirtualDisplay() {
    if (virtualDisplay != null) {
      virtualDisplay.release();
      virtualDisplay = null;
    }
    if (captureSurface != null) {
      captureSurface.release();
      captureSurface = null;
    }
  }

  // This is called on the internal looper thread of {@Code SurfaceTextureHelper}.
  @Override
  public void onFrame(VideoFrame frame) {
    numCapturedFrames++;
    capturerObserver.onFrameCaptured(frame);
  }

  @Override
  public boolean isScreencast() {
    return true;
  }

  public long getNumCapturedFrames() {
    return numCapturedFrames;
  }
}
