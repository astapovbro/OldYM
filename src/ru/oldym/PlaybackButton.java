package ru.oldym;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.widget.Button;

/** Keeps the glyph centered in the button, independent of text and theme padding. */
final class PlaybackButton extends Button {
    private final int iconSize, iconColor, feedbackColor, inset;
    private final Paint feedbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF feedbackRect = new RectF();
    private Drawable icon;
    private int kind = -1;
    private long feedbackUntil;

    PlaybackButton(Context context, int iconSize, int iconColor, int feedbackColor, int inset) {
        super(context);
        this.iconSize = iconSize;
        this.iconColor = iconColor;
        this.feedbackColor = feedbackColor;
        this.inset = inset;
        feedbackPaint.setColor(feedbackColor);
    }

    void setIcon(int kind) {
        if (this.kind == kind) return;
        this.kind = kind;
        icon = PlaybackIcons.icon(kind, iconColor);
        icon.setBounds(0, 0, iconSize, iconSize);
        invalidate();
    }

    void showFeedbackUntil(long until) {
        feedbackUntil = until;
        invalidate();
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        if (feedbackColor != 0) invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth(), h = getHeight();
        long remaining = feedbackColor != 0 ? feedbackUntil - SystemClock.uptimeMillis() : 0;
        if (feedbackColor != 0 && (isPressed() || remaining > 0)
                && w > 2 * inset && h > 2 * inset) {
            feedbackRect.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(feedbackRect, inset, inset, feedbackPaint);
            if (remaining > 0) postInvalidateDelayed(remaining);
        }
        if (icon != null) {
            int saved = canvas.save();
            canvas.translate((w - iconSize) / 2f, (h - iconSize) / 2f);
            icon.draw(canvas);
            canvas.restoreToCount(saved);
        }
    }
}
