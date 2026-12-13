package com.wntgamecheet.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

public class GameAccessibilityService extends AccessibilityService {
    public static GameAccessibilityService instance;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onServiceConnected() {
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    public void tap(float x, float y, int ms) {
        Path p = new Path();
        p.moveTo(x, y);
        gesture(p, Math.max(1, ms));
    }

    public void swipe(float x1, float y1, float x2, float y2, int ms) {
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        gesture(p, Math.max(50, ms));
    }

    public void back() {
        main.post(() -> performGlobalAction(GLOBAL_ACTION_BACK));
    }

    private void gesture(final Path p, final long ms) {
        main.post(() -> {
            GestureDescription.Builder b = new GestureDescription.Builder();
            b.addStroke(new GestureDescription.StrokeDescription(p, 0, ms));
            dispatchGesture(b.build(), null, null);
        });
    }
}
