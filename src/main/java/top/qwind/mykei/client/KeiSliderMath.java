package top.qwind.mykei.client;

final class KeiSliderMath {
    private KeiSliderMath() {
    }

    static int snap(double mouseX, double trackX, double trackWidth, int min, int max, int step) {
        if (max <= min) {
            return min;
        }
        if (step <= 0) {
            step = 1;
        }
        if (trackWidth <= 0) {
            return min;
        }
        double ratio = (mouseX - trackX) / trackWidth;
        ratio = Math.max(0.0, Math.min(1.0, ratio));
        double raw = min + ratio * (max - min);
        long steps = Math.round((raw - min) / step);
        long value = min + steps * step;
        return (int) Math.max(min, Math.min(max, value));
    }
}
