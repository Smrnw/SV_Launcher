package com.smrnw.svlauncher;

import android.app.Activity;
import android.graphics.drawable.ColorDrawable;
import android.view.View;

/** Dims our own window when the Home accessibility service is unavailable. */
abstract class NightActivity extends Activity {
    private final ColorDrawable shade = new ColorDrawable();
    private boolean attached;
    private final Runnable render = this::renderNight;
    private final View.OnLayoutChangeListener resize = (v, l, t, r, b, ol, ot, or, ob) ->
            shade.setBounds(0, 0, r - l, b - t);

    @Override protected void onStart() {
        super.onStart();
        NightMode.get(this).watch(render);
    }

    @Override protected void onStop() {
        NightMode.get(this).unwatch(render);
        setShade(false);
        super.onStop();
    }

    private void renderNight() {
        NightMode mode = NightMode.get(this);
        shade.setColor(mode.color());
        setShade(mode.percent < 100 && !mode.coversOtherApps());
        nightChanged(mode.active);
    }

    void nightChanged(boolean active) {}

    private void setShade(boolean show) {
        if (attached == show) return;
        View decor = getWindow().getDecorView();
        if (show) {
            shade.setBounds(0, 0, decor.getWidth(), decor.getHeight());
            decor.getOverlay().add(shade);
            decor.addOnLayoutChangeListener(resize);
        } else {
            decor.removeOnLayoutChangeListener(resize);
            decor.getOverlay().remove(shade);
        }
        attached = show;
    }
}
