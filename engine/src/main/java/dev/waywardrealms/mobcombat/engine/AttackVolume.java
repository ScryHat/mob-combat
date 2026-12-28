package dev.waywardrealms.mobcombat.engine;

public record AttackVolume(Point origin, double yawRadians, double pitchRadians,
                           double reach, double angleDegrees, Shape shape) {
    public enum Shape { FORWARD, HORIZONTAL, VERTICAL, OVERHEAD }

    public record Point(double x, double y, double z) {
        public Point add(Point other) { return new Point(x + other.x, y + other.y, z + other.z); }
        public Point subtract(Point other) { return new Point(x - other.x, y - other.y, z - other.z); }
        public Point scale(double factor) { return new Point(x * factor, y * factor, z * factor); }
        public double dot(Point other) { return x * other.x + y * other.y + z * other.z; }
        public Point cross(Point other) {
            return new Point(y * other.z - z * other.y, z * other.x - x * other.z, x * other.y - y * other.x);
        }
        public double lengthSquared() { return dot(this); }
    }

    public record Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        public Point center() { return new Point((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2); }
        public Point halfSize() { return new Point((maxX - minX) / 2, (maxY - minY) / 2, (maxZ - minZ) / 2); }
        public Point nearest(Point point) {
            return new Point(Math.clamp(point.x, minX, maxX), Math.clamp(point.y, minY, maxY), Math.clamp(point.z, minZ, maxZ));
        }
    }

    public AttackVolume {
        if (!Double.isFinite(reach) || reach <= 0 || !Double.isFinite(angleDegrees)
                || angleDegrees < 0 || angleDegrees > 360) {
            throw new IllegalArgumentException("Invalid melee volume");
        }
    }

    public Point forward() {
        return new Point(-Math.sin(yawRadians) * Math.cos(pitchRadians),
                -Math.sin(pitchRadians), Math.cos(yawRadians) * Math.cos(pitchRadians));
    }

    public boolean intersects(Box target) {
        Point nearest = target.nearest(origin).subtract(origin);
        if (nearest.lengthSquared() > reach * reach) {
            return false;
        }
        Point forward = forward();
        if (angleDegrees > 0 && angleDegrees < 360
                && !withinAngle(nearest, forward) && !withinAngle(target.center().subtract(origin), forward)) {
            return false;
        }
        Point right = new Point(Math.cos(yawRadians), 0, Math.sin(yawRadians));
        Point up = forward.cross(right);
        Point[] axes = {right, up, forward};
        boolean spin = angleDegrees > 180;
        double halfDepth = spin ? reach : reach / 2;
        Point center = spin ? origin : origin.add(forward.scale(halfDepth));
        double[] extents = switch (shape) {
            case FORWARD -> new double[]{reach / 4, reach / 4, halfDepth};
            case HORIZONTAL -> new double[]{reach, reach / 6, halfDepth};
            case VERTICAL -> new double[]{reach / 6, reach, halfDepth};
            case OVERHEAD -> new double[]{Math.min(0.35, reach / 8), reach, halfDepth};
        };
        Point[] world = {new Point(1, 0, 0), new Point(0, 1, 0), new Point(0, 0, 1)};
        Point delta = target.center().subtract(center);
        Point half = target.halfSize();
        for (Point axis : world) {
            if (separated(axis, delta, half, axes, extents)) return false;
        }
        for (Point axis : axes) {
            if (separated(axis, delta, half, axes, extents)) return false;
            for (Point other : world) {
                if (separated(axis.cross(other), delta, half, axes, extents)) return false;
            }
        }
        return true;
    }

    private boolean withinAngle(Point direction, Point forward) {
        if (direction.lengthSquared() < 1.0e-12) return true;
        return direction.dot(forward) / Math.sqrt(direction.lengthSquared())
                >= Math.cos(Math.toRadians(angleDegrees / 2));
    }

    private static boolean separated(Point axis, Point delta, Point half, Point[] basis, double[] extents) {
        double targetRadius = Math.abs(axis.x) * half.x + Math.abs(axis.y) * half.y + Math.abs(axis.z) * half.z;
        double attackRadius = 0;
        for (int i = 0; i < basis.length; i++) {
            attackRadius += extents[i] * Math.abs(axis.dot(basis[i]));
        }
        return Math.abs(delta.dot(axis)) > targetRadius + attackRadius + 1.0e-8;
    }
}
