package ru.oldym;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Hand-drawn playback glyphs (play / pause / previous / next) for API 5+. */
final class PlaybackIcons {
    static final int PLAY = 0;
    static final int PAUSE = 1;
    static final int PREVIOUS = 2;
    static final int NEXT = 3;

    private PlaybackIcons() {
    }

    static Drawable icon(int kind, int color) {
        return new Glyph(kind, color);
    }

    static void draw(Canvas canvas, Rect bounds, int kind, int color) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);

        float width = bounds.width();
        float height = bounds.height();
        float cx = bounds.left + width / 2f;
        float cy = bounds.top + height / 2f;
        float halfW = width * 0.34f;
        float halfH = height * 0.36f;
        float barW = width * 0.11f;

        if (kind == PLAY) {
            Path path = new Path();
            float playHalfW = width * 0.32f;
            path.moveTo(cx - playHalfW, cy - halfH);
            path.lineTo(cx - playHalfW, cy + halfH);
            path.lineTo(cx + playHalfW, cy);
            path.close();
            canvas.drawPath(path, paint);
        } else if (kind == PAUSE) {
            float halfGap = width * 0.115f;
            float pauseBarW = barW * 1.35f;
            canvas.drawRect(cx - halfGap - pauseBarW, cy - halfH, cx - halfGap, cy + halfH, paint);
            canvas.drawRect(cx + halfGap, cy - halfH, cx + halfGap + pauseBarW, cy + halfH, paint);
        } else if (kind == PREVIOUS) {
            canvas.drawRect(cx - halfW, cy - halfH, cx - halfW + barW, cy + halfH, paint);
            Path path = new Path();
            path.moveTo(cx + halfW, cy - halfH);
            path.lineTo(cx + halfW, cy + halfH);
            path.lineTo(cx - halfW + barW * 0.7f, cy);
            path.close();
            canvas.drawPath(path, paint);
        } else if (kind == NEXT) {
            canvas.drawRect(cx + halfW - barW, cy - halfH, cx + halfW, cy + halfH, paint);
            Path path = new Path();
            path.moveTo(cx - halfW, cy - halfH);
            path.lineTo(cx - halfW, cy + halfH);
            path.lineTo(cx + halfW - barW * 0.7f, cy);
            path.close();
            canvas.drawPath(path, paint);
        }
    }

    private static final class Glyph extends Drawable {
        private final int kind;
        private final int color;

        Glyph(int kind, int color) {
            this.kind = kind;
            this.color = color;
        }

        @Override public void draw(Canvas canvas) {
            PlaybackIcons.draw(canvas, getBounds(), kind, color);
        }

        @Override public int getIntrinsicWidth() {
            return -1;
        }

        @Override public int getIntrinsicHeight() {
            return -1;
        }

        @Override public void setAlpha(int alpha) {
        }

        @Override public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
