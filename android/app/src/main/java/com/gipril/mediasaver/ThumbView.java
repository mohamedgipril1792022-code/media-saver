package com.gipril.mediasaver;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.BitmapShader;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewOutlineProvider;

/** The picture of a download. While it downloads it is grey, and its colours rise from the bottom with the progress. */
final class ThumbView extends View {
    private final Paint grey = new Paint(Paint.FILTER_BITMAP_FLAG), full = new Paint(Paint.FILTER_BITMAP_FLAG), line = new Paint();
    private Bitmap bmp;
    private float p = 1;
    private int icon = R.drawable.ic_play;
    String key = "";

    ThumbView(Context c, final float radius) {
        super(c);
        ColorMatrix m = new ColorMatrix(); m.setSaturation(0);
        m.postConcat(new ColorMatrix(new float[]{.62f, 0, 0, 0, Ui.dark ? 10 : 78, 0, .62f, 0, 0, Ui.dark ? 12 : 80, 0, 0, .62f, 0, Ui.dark ? 34 : 98, 0, 0, 0, 1, 0}));
        grey.setColorFilter(new ColorMatrixColorFilter(m));
        line.setColor(Ui.MANGO);
        setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(radius)); } });
        setClipToOutline(true);
    }

    void set(Bitmap b) { bmp = b; shade(); invalidate(); }
    void icon(int r) { if (icon != r) { icon = r; invalidate(); } }
    void progress(float v) { v = v < 0 ? 0 : v > 1 ? 1 : v; if (v != p) { p = v; invalidate(); } }
    @Override protected void onSizeChanged(int w, int h, int a, int b) { shade(); }

    private void shade() {
        if (bmp == null || getWidth() == 0) { full.setShader(null); grey.setShader(null); return; }
        BitmapShader s = new BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float k = Math.max((float) getWidth() / bmp.getWidth(), (float) getHeight() / bmp.getHeight());
        Matrix m = new Matrix(); m.setScale(k, k); m.postTranslate((getWidth() - bmp.getWidth() * k) / 2, (getHeight() - bmp.getHeight() * k) / 2);
        s.setLocalMatrix(m); full.setShader(s); grey.setShader(s);
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        float y = h * (1 - p);
        if (bmp != null) {
            if (p < 1) c.drawRect(0, 0, w, y, grey);
            c.drawRect(0, y, w, h, full);
        } else {
            c.drawColor(Ui.SOFT);
            if (p < 1) { full.setColor(Ui.ACC); full.setAlpha(110); c.drawRect(0, y, w, h, full); full.setAlpha(255); }
            Drawable d = getContext().getDrawable(icon).mutate();
            int s = Math.min(Ui.dp(26), Math.min(w, h) / 2);
            d.setTint(Ui.ACC); d.setBounds((w - s) / 2, (h - s) / 2, (w + s) / 2, (h + s) / 2); d.draw(c);
        }
        if (p > 0 && p < 1) c.drawRect(0, y - Ui.dp(1), w, y + Ui.dp(1.5f), line);
    }
}
