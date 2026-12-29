package org.bitcrow.blackytv.tv;

import org.bitcrow.blackytv.config.Settings;
import org.bitcrow.blackytv.stream.RelayAddress;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public record PlacedTv(String channel, String name, Vec3 top, float yaw, float width, float height) {

    private static final double WALL_GAP = 0.05;
    private static final double DEFAULT_ASPECT = 16 / 9.0;

    public static PlacedTv onBlock(String channel, String name, BlockHitResult hit, float playerYaw, float width, float height) {
        Direction face = hit.getDirection();
        boolean wall = face.getAxis().isHorizontal();
        Direction view = wall ? face.getOpposite() : Direction.fromYRot(playerYaw);
        double wide = width > 0 ? width : height * DEFAULT_ASPECT;
        double tall = height > 0 ? height : width / DEFAULT_ASPECT;

        Vec3 at = wall ? hit.getLocation().relative(face, WALL_GAP) : hit.getLocation();
        double y = wall ? Math.round(at.y + tall / 2) : face == Direction.UP ? at.y + tall : at.y;
        Vec3 top = view.getAxis() == Direction.Axis.Z
                ? new Vec3(alignToBlocks(at.x, wide), y, at.z)
                : new Vec3(at.x, y, alignToBlocks(at.z, wide));
        return new PlacedTv(channel, name, top, view.toYRot(), width, height);
    }

    private static double alignToBlocks(double center, double width) {
        return Math.round(center - width / 2) + width / 2;
    }

    public static PlacedTv parse(String line) {
        String[] p = line.split(" ");
        return new PlacedTv(p[0], p[1],
                new Vec3(Double.parseDouble(p[2]), Double.parseDouble(p[3]), Double.parseDouble(p[4])),
                Float.parseFloat(p[5]), Float.parseFloat(p[6]), Float.parseFloat(p[7]));
    }

    public String position() {
        return top.x + " " + top.y + " " + top.z + " " + yaw + " " + width + " " + height;
    }

    public PlacedTv moved(double right, double up, double forward) {
        return new PlacedTv(channel, name, TvGeometry.shift(top, yaw, right, up, forward), yaw, width, height);
    }

    public Tv toTv() {
        return new Tv(top, yaw, width, height, RelayAddress.feed(Settings.relay, channel));
    }
}
