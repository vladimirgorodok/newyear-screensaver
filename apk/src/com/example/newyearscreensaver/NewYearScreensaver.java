package com.example.newyearscreensaver;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.io.IOException;

public class NewYearScreensaver extends Activity {
    private static final String TAG = "NYScreensaver";
    private MediaPlayer player;
    private FitSurfaceView surfaceView;
    private ImageView poster;
    private boolean prepared = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B1A10);

        poster = new ImageView(this);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        try {
            Bitmap bmp = BitmapFactory.decodeStream(getAssets().open("poster.png"));
            if (bmp != null) poster.setImageBitmap(bmp);
        } catch (IOException e) {
            Log.w(TAG, "poster missing", e);
        }
        root.addView(poster, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        surfaceView = new FitSurfaceView(this);
        surfaceView.setVisibility(View.INVISIBLE);
        root.addView(surfaceView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        setContentView(root);
        hideSystemUI();

        surfaceView.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override
            public void surfaceCreated(SurfaceHolder holder) {
                startPlayer(holder);
            }

            @Override
            public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}

            @Override
            public void surfaceDestroyed(SurfaceHolder holder) {
                releasePlayer();
            }
        });
    }

    private void startPlayer(SurfaceHolder holder) {
        try {
            AssetFileDescriptor afd = getAssets().openFd("video.mp4");
            player = new MediaPlayer();
            player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            player.setDisplay(holder);
            player.setLooping(true);
            player.setVolume(0f, 0f);
            player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    prepared = true;
                    surfaceView.setVisibility(View.VISIBLE);
                    mp.start();
                }
            });
            player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    Log.w(TAG, "video error " + what + "/" + extra);
                    surfaceView.setVisibility(View.INVISIBLE);
                    poster.setVisibility(View.VISIBLE);
                    return true;
                }
            });
            player.prepareAsync();
        } catch (Exception e) {
            Log.w(TAG, "video unavailable, poster stays", e);
            surfaceView.setVisibility(View.INVISIBLE);
        }
    }

    private void releasePlayer() {
        if (player != null) {
            try { player.release(); } catch (Exception ignored) {}
            player = null;
        }
        prepared = false;
    }

    private void hideSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUI();
    }

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        hideSystemUI();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUI();
        if (prepared && player != null && !player.isPlaying()) {
            player.start();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (player != null && player.isPlaying()) {
            player.pause();
        }
    }

    @Override
    protected void onDestroy() {
        releasePlayer();
        super.onDestroy();
    }

    /** SurfaceView that fills the screen preserving 16:9 (center-crop). */
    public static class FitSurfaceView extends SurfaceView {
        public FitSurfaceView(android.content.Context context) {
            super(context);
            getHolder().setSizeFromLayout();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            int h = MeasureSpec.getSize(heightMeasureSpec);
            if (w > 0 && h > 0) {
                // center-crop 16:9
                if ((float) w / h > 16f / 9f) {
                    h = Math.round(w * 9f / 16f);
                } else {
                    w = Math.round(h * 16f / 9f);
                }
            }
            setMeasuredDimension(w, h);
        }
    }
}
