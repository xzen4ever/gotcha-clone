package com.nezxz.gotchaclone;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.SparseArray;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import java.util.ArrayList;
import java.util.List;
import java.security.SecureRandom;
import java.util.Collections;

public class GotchaView extends View {

    private static final int MAX_TOUCH_POINTS = 10;
    private static final int BLINK_DURATION_MS = 1200;
    private static final int COUNTDOWN_DELAY_MS = 3000 - BLINK_DURATION_MS;
    private static final int REVEAL_DURATION_MS = 400;

    private static final float BASE_RADIUS_DP = 55f;
    private static final float GLOW_RADIUS_DP = 15f;

    private final float baseRadius;
    private final float glowRadius;

    public enum State {
        TRACKING,
        BLINKING,
        REVEALED
    }

    private State currentState = State.TRACKING;

    // Active touch points mapping: pointerId -> TouchPoint
    private final SparseArray<TouchPoint> activePoints = new SparseArray<>();

    // Keep track of pointerId additions to preserve colors
    private final List<Integer> activePointerIds = new ArrayList<>();

    // Paint configurations
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    // Dynamic scale for the central number (heartbeat effect)
    private float numberScale = 1.0f;
    private float numberAlpha = 1.0f;

    // Timer & Handler for 3-second stable finger quantity
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private final Runnable countdownRunnable = this::triggerBlinkingPhase;

    // Animators
    private ValueAnimator blinkAnimator;
    private ValueAnimator revealAnimator;
    private ValueAnimator numberHeartbeatAnimator;
    private ValueAnimator numberAlphaAnimator;

    // Winner details
    private int winnerPointerId = -1;

    // Color definitions
    private final int[] beautifulColors = new int[]{
            Color.parseColor("#FF1493"), // Neon Pink
            Color.parseColor("#00E175"), // Lime Green
            Color.parseColor("#00D2FF"), // Electric Blue
            Color.parseColor("#9B5DE5"), // Radiant Purple
            Color.parseColor("#FF9F1C"), // Vibrant Orange
            Color.parseColor("#FF5E5B"), // Coral Red
            Color.parseColor("#00F5D4"), // Glowing Teal
            Color.parseColor("#FFD700"), // Radiant Gold
            Color.parseColor("#8338EC"), // Intense Violet
            Color.parseColor("#3A86C8")  // Deep Sky Blue
    };
    private final SecureRandom random = new SecureRandom();

    // TouchPoint helper class
    private static class TouchPoint {
        int pointerId;
        float x;
        float y;
        int color;
        float scale = 0.0f; // Animates from 0.0 to 1.0
        float alpha = 1.0f; // Animates during blinking / fade-out
        ValueAnimator spawnAnimator;
    }

    public GotchaView(Context context) {
        this(context, null);
    }

    public GotchaView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GotchaView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = getResources().getDisplayMetrics().density;
        baseRadius = BASE_RADIUS_DP * density;
        glowRadius = GLOW_RADIUS_DP * density;

        initPaints();
    }

    private void initPaints() {
        fillPaint.setStyle(Paint.Style.FILL);
        glowPaint.setStyle(Paint.Style.FILL);

        textPaint.setColor(Color.parseColor("#E0E0E0"));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextSize(120 * getResources().getDisplayMetrics().density); // Large size
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int actionIndex = event.getActionIndex();
        int pointerId = event.getPointerId(actionIndex);

        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                handlePointerDown(pointerId, event.getX(actionIndex), event.getY(actionIndex));
                break;

            case MotionEvent.ACTION_MOVE:
                handlePointerMove(event);
                break;

            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                handlePointerUp(pointerId);
                break;

            case MotionEvent.ACTION_CANCEL:
                resetGame();
                break;
        }

        invalidate();
        return true;
    }

    private void handlePointerDown(int pointerId, float x, float y) {
        // If we are in blinking or revealed state, any new touch resets the game back to tracking
        if (currentState != State.TRACKING) {
            resetGame();
        }

        if (activePoints.size() >= MAX_TOUCH_POINTS) {
            return; // Enforce maximum 10 touch points
        }

        TouchPoint point = new TouchPoint();
        point.pointerId = pointerId;
        point.x = x;
        point.y = y;
        point.color = getRandomUnusedColor();
        point.scale = 0.0f;
        point.alpha = 1.0f;

        activePoints.put(pointerId, point);
        activePointerIds.add(pointerId);

        // Animate the spawn (scale up from 0 to 1 with an overshoot/spring effect)
        point.spawnAnimator = ValueAnimator.ofFloat(0.0f, 1.0f);
        point.spawnAnimator.setDuration(300);
        point.spawnAnimator.setInterpolator(new OvershootInterpolator(1.5f));
        point.spawnAnimator.addUpdateListener(animation -> {
            point.scale = (float) animation.getAnimatedValue();
            invalidate();
        });
        point.spawnAnimator.start();

        // Animate central number heartbeat scale
        triggerNumberHeartbeat();

        // Manage selection timer
        restartCountdown();
    }

    private void handlePointerMove(MotionEvent event) {
        // Points can only move if we are in TRACKING or BLINKING state (winner is locked in REVEALED state)
        if (currentState == State.REVEALED) {
            return;
        }

        int pointerCount = event.getPointerCount();
        for (int i = 0; i < pointerCount; i++) {
            int pointerId = event.getPointerId(i);
            TouchPoint point = activePoints.get(pointerId);
            if (point != null) {
                point.x = event.getX(i);
                point.y = event.getY(i);
            }
        }
    }

    private void handlePointerUp(int pointerId) {
        TouchPoint point = activePoints.get(pointerId);
        if (point != null) {
            if (point.spawnAnimator != null) {
                point.spawnAnimator.cancel();
            }
            activePoints.remove(pointerId);
            activePointerIds.remove((Integer) pointerId);
        }

        // If any finger is lifted, always reset/return to tracking
        if (currentState != State.TRACKING) {
            resetGame();
        } else {
            triggerNumberHeartbeat();
            restartCountdown();
        }
    }

    private void restartCountdown() {
        timerHandler.removeCallbacks(countdownRunnable);
        // Only run selection countdown if there are at least 2 touch points
        if (currentState == State.TRACKING && activePoints.size() >= 2) {
            timerHandler.postDelayed(countdownRunnable, COUNTDOWN_DELAY_MS);
        }
    }

    private void triggerBlinkingPhase() {
        currentState = State.BLINKING;

        // Fade out center touch count
        animateNumberAlpha(0.0f);

        // Blinking animator (rapid pulsing of alpha)
        blinkAnimator = ValueAnimator.ofFloat(1.0f, 0.2f);
        blinkAnimator.setDuration(150); // Fast blink interval
        blinkAnimator.setRepeatCount(BLINK_DURATION_MS / 150);
        blinkAnimator.setRepeatMode(ValueAnimator.REVERSE);
        blinkAnimator.addUpdateListener(animation -> {
            float animAlpha = (float) animation.getAnimatedValue();
            for (int i = 0; i < activePoints.size(); i++) {
                TouchPoint point = activePoints.valueAt(i);
                point.alpha = animAlpha;
            }
            invalidate();
        });
        blinkAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (currentState == State.BLINKING) {
                    selectWinner();
                }
            }
        });
        blinkAnimator.start();
    }

    private void selectWinner() {
        if (activePoints.size() == 0) {
            resetGame();
            return;
        }

        currentState = State.REVEALED;

        // Extra layer of randomness: shuffle the list before picking
        Collections.shuffle(activePointerIds, random);

        // Pick random winner from current pointer IDs
        int randomIndex = random.nextInt(activePointerIds.size());
        winnerPointerId = activePointerIds.get(randomIndex);

        // Animate selection reveal
        revealAnimator = ValueAnimator.ofFloat(0.0f, 1.0f);
        revealAnimator.setDuration(REVEAL_DURATION_MS);
        revealAnimator.setInterpolator(new OvershootInterpolator(1.2f));
        revealAnimator.addUpdateListener(animation -> {
            float progress = (float) animation.getAnimatedValue();

            for (int i = 0; i < activePoints.size(); i++) {
                TouchPoint point = activePoints.valueAt(i);
                if (point.pointerId == winnerPointerId) {
                    // Winner circle doubles in size (scale 1.0 to 2.0)
                    point.scale = 1.0f + progress;
                    point.alpha = 1.0f;
                } else {
                    // Losers scale down to 0 and fade out
                    point.scale = 1.0f - progress;
                    point.alpha = 1.0f - progress;
                }
            }
            invalidate();
        });
        revealAnimator.start();
    }

    private void resetGame() {
        // Cancel all active animators
        if (blinkAnimator != null) {
            blinkAnimator.cancel();
        }
        if (revealAnimator != null) {
            revealAnimator.cancel();
        }
        timerHandler.removeCallbacks(countdownRunnable);

        currentState = State.TRACKING;
        winnerPointerId = -1;

        // Animate central number back in if touches exist
        animateNumberAlpha(1.0f);

        // Reset scales and opacities for surviving points
        for (int i = 0; i < activePoints.size(); i++) {
            TouchPoint point = activePoints.valueAt(i);
            point.scale = 1.0f;
            point.alpha = 1.0f;
        }

        invalidate();
    }

    private int getRandomUnusedColor() {
        // Get colors that are not currently held by active touch points
        List<Integer> availableColors = new ArrayList<>();
        for (int color : beautifulColors) {
            boolean isUsed = false;
            for (int i = 0; i < activePoints.size(); i++) {
                if (activePoints.valueAt(i).color == color) {
                    isUsed = true;
                    break;
                }
            }
            if (!isUsed) {
                availableColors.add(color);
            }
        }

        if (availableColors.isEmpty()) {
            return beautifulColors[random.nextInt(beautifulColors.length)];
        }
        return availableColors.get(random.nextInt(availableColors.size()));
    }

    private void triggerNumberHeartbeat() {
        if (numberHeartbeatAnimator != null) {
            numberHeartbeatAnimator.cancel();
        }
        numberHeartbeatAnimator = ValueAnimator.ofFloat(1.0f, 1.25f, 1.0f);
        numberHeartbeatAnimator.setDuration(200);
        numberHeartbeatAnimator.addUpdateListener(animation -> {
            numberScale = (float) animation.getAnimatedValue();
            invalidate();
        });
        numberHeartbeatAnimator.start();
    }

    private void animateNumberAlpha(float targetAlpha) {
        if (numberAlphaAnimator != null) {
            numberAlphaAnimator.cancel();
        }
        numberAlphaAnimator = ValueAnimator.ofFloat(numberAlpha, targetAlpha);
        numberAlphaAnimator.setDuration(250);
        numberAlphaAnimator.addUpdateListener(animation -> {
            numberAlpha = (float) animation.getAnimatedValue();
            invalidate();
        });
        numberAlphaAnimator.start();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        // 1. Draw central touch count number (rendered beautifully in gray)
        drawCentralCount(canvas);

        // 2. Draw all active circles with glowing effect
        drawTouchCircles(canvas);
    }

    private void drawCentralCount(Canvas canvas) {
        int count = activePoints.size();
        String text = String.valueOf(count);

        textPaint.setAlpha((int) (numberAlpha * 255));

        canvas.save();
        // Scale the canvas from the center for the heartbeat effect
        canvas.scale(numberScale, numberScale, getWidth() / 2f, getHeight() / 2f);

        // Center calculations
        float x = getWidth() / 2f;
        float y = (getHeight() / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f);

        canvas.drawText(text, x, y, textPaint);
        canvas.restore();
    }

    private void drawTouchCircles(Canvas canvas) {
        for (int i = 0; i < activePoints.size(); i++) {
            TouchPoint point = activePoints.valueAt(i);
            if (point.scale <= 0.0f) {
                continue;
            }

            float currentRadius = baseRadius * point.scale;
            float currentGlowRadius = currentRadius + glowRadius;

            // Draw glowing halo (Radial gradient radiating outward from color to completely transparent)
            if (point.alpha > 0.01f) {
                RadialGradient glowShader = getRadialGradient(point, currentGlowRadius);

                glowPaint.setShader(glowShader);
                canvas.drawCircle(point.x, point.y, currentGlowRadius, glowPaint);

                // Draw central solid circle
                fillPaint.setColor(point.color);
                fillPaint.setAlpha((int) (255 * point.alpha));
                canvas.drawCircle(point.x, point.y, currentRadius, fillPaint);
            }
        }
    }

    @NonNull
    private static RadialGradient getRadialGradient(TouchPoint point, float currentGlowRadius) {
        int glowColor = ColorUtils.setAlphaComponent(point.color, (int) (40 * point.alpha));
        int transparentColor = ColorUtils.setAlphaComponent(point.color, 0);

        return new RadialGradient(
                point.x, point.y,
                currentGlowRadius,
                new int[]{glowColor, glowColor, transparentColor},
                new float[]{0.0f, 0.6f, 1.0f},
                Shader.TileMode.CLAMP
        );
    }
}
