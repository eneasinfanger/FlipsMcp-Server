package ch.eneas.flips.mcp.internal;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The columns that a path of a given width covers, along a polyline or a smooth curve through its points.
 */
final class PathColumns {
    record Point(double x, double z) {
    }

    record Column(int x, int z) {
    }

    private PathColumns() {
    }

    /**
     * @param smooth whether the path is a curve through the points instead of straight lines between them
     * @param limit  most columns the path may cover
     * @throws IllegalArgumentException if the path covers more columns than the limit
     */
    static Set<Column> cover(List<Point> points, int width, boolean smooth, long limit) {
        List<Point> line = smooth ? curve(points) : points;
        double radius = width / 2.0;
        double length = 0;
        for (int i = 1; i < line.size(); i++) {
            length += distance(line.get(i - 1), line.get(i));
        }
        checkSize((long) ((length + 1) * (width + 1)) / 2, limit);
        Set<Column> columns = new LinkedHashSet<>();
        if (line.size() == 1) {
            addNear(columns, line.get(0), line.get(0), radius);
        }
        for (int i = 1; i < line.size(); i++) {
            addNear(columns, line.get(i - 1), line.get(i), radius);
            checkSize(columns.size(), limit);
        }
        return columns;
    }

    private static void checkSize(long columns, long limit) {
        if (columns > limit) {
            throw new IllegalArgumentException("The path covers about " + columns + " columns, the maximum is " + limit
                + ". Paint it in parts or make it narrower");
        }
    }

    private static void addNear(Set<Column> columns, Point a, Point b, double radius) {
        int minX = (int) Math.floor(Math.min(a.x(), b.x()) - radius);
        int maxX = (int) Math.ceil(Math.max(a.x(), b.x()) + radius);
        int minZ = (int) Math.floor(Math.min(a.z(), b.z()) - radius);
        int maxZ = (int) Math.ceil(Math.max(a.z(), b.z()) + radius);
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (distanceToSegment(x, z, a, b) <= radius) {
                    columns.add(new Column(x, z));
                }
            }
        }
    }

    private static double distanceToSegment(double x, double z, Point a, Point b) {
        double dx = b.x() - a.x();
        double dz = b.z() - a.z();
        double lengthSquared = dx * dx + dz * dz;
        double t = lengthSquared == 0 ? 0 : ((x - a.x()) * dx + (z - a.z()) * dz) / lengthSquared;
        t = Math.max(0, Math.min(1, t));
        return Math.hypot(x - (a.x() + t * dx), z - (a.z() + t * dz));
    }

    private static double distance(Point a, Point b) {
        return Math.hypot(b.x() - a.x(), b.z() - a.z());
    }

    /**
     * A Catmull-Rom spline through the points, sampled about once per block.
     */
    static List<Point> curve(List<Point> points) {
        if (points.size() < 3) {
            return points;
        }
        List<Point> result = new ArrayList<>();
        for (int i = 0; i < points.size() - 1; i++) {
            Point p0 = points.get(Math.max(0, i - 1));
            Point p1 = points.get(i);
            Point p2 = points.get(i + 1);
            Point p3 = points.get(Math.min(points.size() - 1, i + 2));
            int samples = Math.max(1, (int) Math.ceil(distance(p1, p2)));
            for (int s = 0; s < samples; s++) {
                double t = s / (double) samples;
                result.add(new Point(spline(p0.x(), p1.x(), p2.x(), p3.x(), t),
                    spline(p0.z(), p1.z(), p2.z(), p3.z(), t)));
            }
        }
        result.add(points.get(points.size() - 1));
        return result;
    }

    private static double spline(double p0, double p1, double p2, double p3, double t) {
        return 0.5 * (2 * p1 + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t
            + (-p0 + 3 * p1 - 3 * p2 + p3) * t * t * t);
    }
}
