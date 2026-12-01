package com.smrnw.svlauncher;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.HorizontalScrollView;

/** Reports visible-row changes so off-screen app cards can release their bitmaps. */
public final class WatchableHorizontalScrollView extends HorizontalScrollView {

    private Runnable viewportListener;

    public WatchableHorizontalScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void setViewportListener(Runnable listener) {
        viewportListener = listener;
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        // The row can be rebuilt without changing the scroll position or outer bounds.
        if (viewportListener != null) viewportListener.run();
    }

    @Override
    protected void onScrollChanged(int x, int y, int oldX, int oldY) {
        super.onScrollChanged(x, y, oldX, oldY);
        if (viewportListener != null) viewportListener.run();
    }
}
