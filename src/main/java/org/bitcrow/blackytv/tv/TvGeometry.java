package org.bitcrow.blackytv.tv;

import net.minecraft.world.phys.Vec3;

public record TvGeometry(double centerX, double centerZ, double top, double videoTop,
                         double frontX, double frontZ, double rightX, double rightZ,
                         double width, double height, double videoWidth, double videoHeight) {

    public record Hit(double u, double v, double distance, double x, double y, double z) {
    }

    public static Vec3 shift(Vec3 origin, float yaw, double right, double up, double forward) {
        double radians = Math.toRadians(yaw);
        double frontX = -Math.sin(radians), frontZ = Math.cos(radians);
        return origin.add(-frontX * forward - frontZ * right, up, -frontZ * forward + frontX * right);
    }

    public static TvGeometry of(Tv tv, float aspect) {
        double radians = Math.toRadians(tv.yaw());
        double frontX = -Math.sin(radians), frontZ = Math.cos(radians);
        double rightX = -frontZ, rightZ = frontX;

        double width = tv.width(), height = tv.height();
        if (width <= 0) width = height * aspect;
        if (height <= 0) height = width / aspect;

        double videoWidth = width, videoHeight = width / aspect;
        if (videoHeight > height) {
            videoHeight = height;
            videoWidth = height * aspect;
        }
        double top = tv.top().y;
        double videoTop = top - (height - videoHeight) / 2;

        return new TvGeometry(tv.top().x, tv.top().z, top, videoTop, frontX, frontZ, rightX, rightZ, width, height, videoWidth, videoHeight);
    }

    public Hit raycast(double ox, double oy, double oz, double dx, double dy, double dz) {
        double facing = dx * frontX + dz * frontZ;
        if (Math.abs(facing) < 1e-6) return null;
        double t = ((centerX - ox) * frontX + (centerZ - oz) * frontZ) / facing;
        if (t <= 0) return null;

        double hx = ox + dx * t, hy = oy + dy * t, hz = oz + dz * t;
        double along = (hx - centerX) * rightX + (hz - centerZ) * rightZ;
        double u = (along + videoWidth / 2) / videoWidth;
        double v = (videoTop - hy) / videoHeight;
        if (u < 0 || u > 1 || v < 0 || v > 1) return null;

        double distance = t * Math.sqrt(dx * dx + dy * dy + dz * dz);
        return new Hit(u, v, distance, hx, hy, hz);
    }

    public double distanceTo(double x, double y, double z) {
        double along = (x - centerX) * rightX + (z - centerZ) * rightZ;
        double depth = (x - centerX) * frontX + (z - centerZ) * frontZ;
        double side = Math.max(0, Math.abs(along) - width / 2);
        double vertical = y > top ? y - top : Math.max(0, (top - height) - y);
        return Math.sqrt(side * side + vertical * vertical + depth * depth);
    }

    public double[] pointAt(double u, double v) {
        double along = u * videoWidth - videoWidth / 2;
        return new double[]{centerX + rightX * along, videoTop - v * videoHeight, centerZ + rightZ * along};
    }
}
