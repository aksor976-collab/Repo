package com.deeptechtr.usbtools;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Custom live glowing cyan line chart for USB Benchmark MB/s visualization.
 */
public class SpeedChartView extends View {
    private final List<Float> samples = new ArrayList<>();
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public SpeedChartView(Context context) {
        super(context);
        gridPaint.setColor(Color.parseColor("#223244"));
        gridPaint.setStrokeWidth(2f);

        linePaint.setColor(Color.parseColor("#4FC3F7"));
        linePaint.setStrokeWidth(6f);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        textPaint.setColor(Color.parseColor("#8FA3B8"));
        textPaint.setTextSize(28f);
    }

    public void clearSamples() {
        samples.clear();
        invalidate();
    }

    public void addSample(float mbps) {
        samples.add(mbps);
        if (samples.size() > 30) samples.remove(0);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float pad = 24f;

        // Draw horizontal grid lines
        for (int i = 0; i <= 3; i++) {
            float y = pad + (i * (h - 2 * pad) / 3f);
            canvas.drawLine(pad, y, w - pad, y, gridPaint);
        }

        if (samples.size() < 2) {
            canvas.drawText("MB/s Live Chart", pad, h / 2f, textPaint);
            return;
        }

        float max = 10f;
        for (float s : samples) if (s > max) max = s;
        max *= 1.15f;

        Path path = new Path();
        for (int i = 0; i < samples.size(); i++) {
            float x = pad + (i * (w - 2 * pad) / (samples.size() - 1));
            float y = (h - pad) - ((samples.get(i) / max) * (h - 2 * pad));
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        canvas.drawPath(path, linePaint);
        canvas.drawText(String.format("Peak: %.1f MB/s", max / 1.15f), pad, pad + 26f, textPaint);
    }
}
