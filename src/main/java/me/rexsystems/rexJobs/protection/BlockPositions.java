package me.rexsystems.rexJobs.protection;

/**
 * Packs a block position inside its chunk into one int: 12 bits of height (-2048..2047), 4 bits each of x and z.
 */
public final class BlockPositions {

    private BlockPositions() {
    }

    public static int pack(int x, int y, int z) {
        return ((y + 2048) & 0xFFF) << 8 | (x & 15) << 4 | (z & 15);
    }

    public static int x(int packed) {
        return (packed >> 4) & 15;
    }

    public static int z(int packed) {
        return packed & 15;
    }

    public static int y(int packed) {
        return ((packed >> 8) & 0xFFF) - 2048;
    }

    public static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkZ << 32) | (chunkX & 0xFFFFFFFFL);
    }
}
