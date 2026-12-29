package tv.orbit.launcher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

final class WeatherMark extends Drawable {
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final WeatherReading.Type type;

    WeatherMark(WeatherReading.Type type, int color) {
        this.type = type;
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(1.7f);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setColor(color);
    }

    @Override public int getIntrinsicWidth() { return 24; }
    @Override public int getIntrinsicHeight() { return 24; }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void setAlpha(int alpha) { pen.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { pen.setColorFilter(filter); }

    @Override public void draw(Canvas c) {
        Rect bounds = getBounds();
        c.save();
        c.translate(bounds.left, bounds.top);
        c.scale(bounds.width() / 24f, bounds.height() / 24f);
        switch (type) {
            case SUN:
                c.drawCircle(12, 12, 4, pen);
                for (int ray = 0; ray < 8; ray++) {
                    c.drawLine(12, 2, 12, 5, pen);
                    c.rotate(45, 12, 12);
                }
                break;
            case NIGHT:
                moon(c, 1, 0, 0);
                break;
            case PARTLY:
                c.drawArc(6, 6, 14, 14, 171, 157, false, pen);
                c.drawLine(10, 2, 10, 4, pen);
                c.drawLine(3, 5, 5, 7, pen);
                c.drawLine(1.5f, 10, 3.5f, 10, pen);
                c.drawLine(15, 5, 17, 3, pen);
                cloud(c, 4, 7, .83f);
                break;
            case PARTLY_NIGHT:
                moon(c, .62f, 1, 1);
                cloud(c, 5, 8, .83f);
                break;
            case CLOUD:
                cloud(c, 0, 4, 1);
                break;
            case FOG:
                c.drawLine(4, 7, 17, 7, pen);
                c.drawLine(7, 12, 21, 12, pen);
                c.drawLine(3, 17, 16, 17, pen);
                break;
            case DRIZZLE:
                cloud(c, 0, 0, 1);
                c.drawLine(7, 19, 7, 20, pen);
                c.drawLine(12, 19, 12, 20, pen);
                c.drawLine(17, 19, 17, 20, pen);
                break;
            case RAIN:
            case SHOWERS:
                cloud(c, 0, 0, 1);
                c.drawLine(8, 18, 6, 22, pen);
                c.drawLine(13, 18, 11, 22, pen);
                c.drawLine(18, 18, 16, 22, pen);
                break;
            case ICE:
                cloud(c, 0, 0, 1);
                c.drawLine(8, 18, 6, 22, pen);
                flake(c, 16, 20);
                break;
            case SNOW:
                cloud(c, 0, 0, 1);
                flake(c, 8, 20);
                flake(c, 16, 20);
                break;
            case STORM:
                cloud(c, 0, -2, 1);
                Path bolt = new Path();
                bolt.moveTo(13, 15);
                bolt.lineTo(10, 19);
                bolt.lineTo(14, 19);
                bolt.lineTo(11, 23);
                c.drawPath(bolt, pen);
                break;
            default:
                c.drawRoundRect(9, 3, 15, 16, 3, 3, pen);
                c.drawCircle(12, 18, 3.5f, pen);
                c.drawLine(12, 10, 12, 18, pen);
        }
        c.restore();
    }

    private void cloud(Canvas c, float x, float y, float scale) {
        c.save();
        c.translate(x, y);
        c.scale(scale, scale);
        Path cloud = new Path();
        cloud.moveTo(6, 15);
        cloud.cubicTo(1, 15, 1, 8, 6, 8);
        cloud.cubicTo(7, 2, 16, 2, 17, 8);
        cloud.cubicTo(23, 7, 24, 15, 18, 15);
        cloud.close();
        c.drawPath(cloud, pen);
        c.restore();
    }

    private void moon(Canvas c, float scale, float x, float y) {
        c.save();
        c.translate(x, y);
        c.scale(scale, scale);
        Path moon = new Path();
        moon.moveTo(14, 3);
        moon.cubicTo(4, 1, 0, 17, 9, 20);
        moon.cubicTo(14, 23, 20, 19, 21, 15);
        moon.cubicTo(12, 18, 8, 8, 14, 3);
        c.drawPath(moon, pen);
        c.restore();
    }

    private void flake(Canvas c, float x, float y) {
        c.drawLine(x - 1.6f, y - 1.6f, x + 1.6f, y + 1.6f, pen);
        c.drawLine(x - 1.6f, y + 1.6f, x + 1.6f, y - 1.6f, pen);
    }
}
