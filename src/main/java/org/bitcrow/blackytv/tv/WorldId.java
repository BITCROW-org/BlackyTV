package org.bitcrow.blackytv.tv;

import org.bitcrow.blackytv.mixin.BiomeManagerAccessor;
import net.minecraft.world.level.Level;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

final class WorldId {

    private static final int BYTES = 16;

    private WorldId() {
    }

    static String of(Level level) {
        long seed = ((BiomeManagerAccessor) level.getBiomeManager()).blackytv$hashedSeed();
        String text = seed + "/" + level.dimension().identifier();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, BYTES);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
