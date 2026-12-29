package org.bitcrow.blackytv.tv;

import org.bitcrow.blackytv.stream.RelayAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.Vec3;

public record Tv(Vec3 top, float yaw, float width, float height, String feed) {

    public static final String SIGN_ID = "blackytv:screen";
    public static final String SPEAKER_ID = "blackytv:speaker";
    public static final String LOCAL_FEED = "";
    public static final float MAX_WIDTH = 100;
    public static final float MAX_HEIGHT = 56;
    private static final double DEPTH_BEHIND_SIGN = 0.55;

    public boolean isLocal() {
        return feed.isEmpty();
    }

    public record Size(float width, float height) {
    }

    public record Speaker(BlockPos pos, String feed) {
    }

    static String[] lines(SignBlockEntity sign) {
        String[] lines = new String[4];
        for (int i = 0; i < 4; i++) lines[i] = sign.getFrontText().getMessage(i, false).getString().trim();
        return lines;
    }

    public static Speaker speakerFromSign(SignBlockEntity sign) {
        String[] lines = lines(sign);
        if (!lines[0].equalsIgnoreCase(SPEAKER_ID)) return null;
        String feed = feed(lines[1] + " " + lines[2] + " " + lines[3]);
        return feed.isEmpty() ? null : new Speaker(sign.getBlockPos(), feed);
    }

    static String feed(String args) {
        String channel = null, host = null;
        for (String arg : args.split("\\s+")) {
            if (arg.startsWith("ch:") && arg.length() > 3) channel = arg.substring(3).toLowerCase();
            else if (arg.startsWith("@") && arg.length() > 1) host = arg.substring(1);
        }
        return channel == null ? LOCAL_FEED : RelayAddress.feed(RelayAddress.resolve(host), channel);
    }

    public static Tv fromSign(SignBlockEntity sign) {
        String[] lines = lines(sign);
        if (!lines[0].equalsIgnoreCase(SIGN_ID)) return null;

        String args = lines[2] + " " + lines[3];
        Vec3 offset = Vec3.ZERO;
        for (String arg : args.split("\\s+"))
            if (arg.startsWith("off:")) offset = parseOffset(arg.substring(4), offset);

        float yaw = sign.getBlockState().getBlock() instanceof SignBlock block ? block.getYRotationDegrees(sign.getBlockState()) : 0;
        Size size = parseSize(lines[1]);
        Vec3 top = TvGeometry.shift(Vec3.atBottomCenterOf(sign.getBlockPos()), yaw, offset.x, offset.y, offset.z + DEPTH_BEHIND_SIGN);
        return new Tv(top, yaw, size.width(), size.height(), feed(args));
    }

    public static Size parseSize(String text) {
        float width = 16, height = 9;
        String[] size = text.toLowerCase().split("x");
        try {
            width = Math.min(MAX_WIDTH, Float.parseFloat(size[0]));
            height = Math.min(MAX_HEIGHT, Float.parseFloat(size[1]));
        } catch (RuntimeException ignored) {
        }
        if (width <= 0 && height <= 0) {
            width = 16;
            height = 9;
        }
        return new Size(width, height);
    }

    private static Vec3 parseOffset(String text, Vec3 fallback) {
        String[] parts = text.split(",");
        try {
            return new Vec3(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]));
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
