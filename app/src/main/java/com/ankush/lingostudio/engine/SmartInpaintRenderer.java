package com.ankush.lingostudio.engine;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.util.List;

public class SmartInpaintRenderer {

    /**
     * Renders spatial translated text directly onto a copy of the original graph/image.
     * Samples perimeter background colors and matches text contrast automatically.
     */
    public static Bitmap renderFullOverlay(Bitmap original, List<MultiScriptOcrEngine.DetectedLine> lines, boolean drawBoxOutlines) {
        Bitmap out = original.copy(Bitmap.Config.ARGB_8888, true);
        Canvas canvas = new Canvas(out);

        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setStyle(Paint.Style.FILL);

        Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        outlinePaint.setStyle(Paint.Style.STROKE);
        outlinePaint.setStrokeWidth(2f);

        TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        int imgW = out.getWidth();
        int imgH = out.getHeight();

        for (MultiScriptOcrEngine.DetectedLine item : lines) {
            Rect r = item.box;
            int padX = Math.max(4, (int) (r.height() * 0.14f));
            int padY = Math.max(3, (int) (r.height() * 0.12f));

            float left = Math.max(0, r.left - padX);
            float top = Math.max(0, r.top - padY);
            float right = Math.min(imgW, r.right + padX);
            float bottom = Math.min(imgH, r.bottom + padY);
            RectF patch = new RectF(left, top, right, bottom);

            int bgColor = samplePerimeterColor(original, r);
            bgPaint.setColor(Color.argb(244, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor)));

            float radius = Math.min(10f, patch.height() * 0.22f);
            canvas.drawRoundRect(patch, radius, radius, bgPaint);

            double lum = 0.299 * Color.red(bgColor) + 0.587 * Color.green(bgColor) + 0.114 * Color.blue(bgColor);
            boolean darkBg = lum < 140.0;
            textPaint.setColor(darkBg ? Color.WHITE : Color.rgb(15, 23, 42));

            if (drawBoxOutlines) {
                outlinePaint.setColor(Color.parseColor("#38BDF8"));
            } else {
                outlinePaint.setColor(darkBg ? Color.argb(50, 255, 255, 255) : Color.argb(40, 0, 0, 0));
            }
            canvas.drawRoundRect(patch, radius, radius, outlinePaint);

            int availW = Math.max(16, (int) (patch.width() - padX * 1.4f));
            int availH = Math.max(12, (int) (patch.height() - padY));

            float textSize = Math.max(11f, availH * 0.78f);
            StaticLayout layout = makeLayout(item.translatedText, textPaint, availW, textSize);

            while (textSize > 9.5f && (layout.getHeight() > availH * 1.15f || layout.getLineCount() > 2)) {
                textSize -= 1.5f;
                layout = makeLayout(item.translatedText, textPaint, availW, textSize);
            }

            canvas.save();
            float tx = patch.left + (patch.width() - availW) / 2f;
            float ty = patch.top + Math.max(0f, (patch.height() - layout.getHeight()) / 2f);
            canvas.translate(tx, ty);
            layout.draw(canvas);
            canvas.restore();
        }
        return out;
    }

    private static StaticLayout makeLayout(String text, TextPaint paint, int width, float size) {
        paint.setTextSize(size);
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.0f)
                .setIncludePad(false)
                .build();
    }

    private static int samplePerimeterColor(Bitmap bmp, Rect r) {
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        long sumR = 0, sumG = 0, sumB = 0;
        int count = 0;

        int topY = Math.max(0, r.top - 3);
        int botY = Math.min(h - 1, r.bottom + 3);
        int step = Math.max(1, r.width() / 8);

        for (int x = Math.max(0, r.left); x <= Math.min(w - 1, r.right); x += step) {
            int c1 = bmp.getPixel(x, topY);
            sumR += Color.red(c1);
            sumG += Color.green(c1);
            sumB += Color.blue(c1);
            count++;

            int c2 = bmp.getPixel(x, botY);
            sumR += Color.red(c2);
            sumG += Color.green(c2);
            sumB += Color.blue(c2);
            count++;
        }
        if (count == 0) return Color.rgb(18, 22, 30);
        return Color.rgb((int) (sumR / count), (int) (sumG / count), (int) (sumB / count));
    }
}
