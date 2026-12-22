package top.qwind.mykei.action;

public final class ReachCheck {
    private ReachCheck() {
    }

    public static boolean withinDistance(double eyeX, double eyeY, double eyeZ,
                                         double targetX, double targetY, double targetZ, double maxDistance) {
        if (!validReach(maxDistance)) {
            return false;
        }
        double dx = targetX - eyeX;
        double dy = targetY - eyeY;
        double dz = targetZ - eyeZ;
        if (!Double.isFinite(dx) || !Double.isFinite(dy) || !Double.isFinite(dz)) {
            return false;
        }
        double distanceSq = dx * dx + dy * dy + dz * dz;
        return distanceSq <= maxDistance * maxDistance;
    }

    public static boolean validReach(double maxDistance) {
        return Double.isFinite(maxDistance) && maxDistance > 0.0;
    }
}
