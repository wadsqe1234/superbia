package com.superbia.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 「下界高压锅」多方块结构的形状定义与检测。
 *
 * <h2>形状（3 层 × 3×3）</h2>
 * <pre>
 * 第 3 层（顶盖）：N N N / N B N / N N N
 * 第 2 层（主体）：N B N / B C B / N B N      C = 下界高压锅核心（控制器）
 * 第 1 层（底座）：N N N / N B N / N N N
 * </pre>
 * N = 下界砖块，B = 人造基岩，C = 下界高压锅核心。
 *
 * <p>检测以**核心方块**为原点：核心位于第 2 层中心。</p>
 */
public final class CookerStructure {
    private CookerStructure() {}

    /** 每层 3×3 的相对坐标字符：y=-1 底座、y=0 主体、y=+1 顶盖。 */
    private static final String[][] LAYERS = {
            {"NNN", "NBN", "NNN"},   // y = -1
            {"NBN", "BCB", "NBN"},   // y = 0（C 就是控制器本身）
            {"NNN", "NBN", "NNN"},   // y = +1
    };

    /** 结构内的 27 个相对位置（含控制器）。 */
    public static final int RADIUS = 1;

    /** 第 i 个相对位置对应的字符；'-' 表示该位置应是控制器自身。 */
    public static char charAt(int dx, int dy, int dz) {
        if (dx < -1 || dx > 1 || dz < -1 || dz > 1 || dy < -1 || dy > 1) {
            return '?';
        }
        return LAYERS[dy + 1][dz + 1].charAt(dx + 1);
    }

    /** 字符对应的方块；'C' 返回 null（控制器自身）。 */
    public static BlockState blockFor(char c) {
        return switch (c) {
            case 'N' -> Blocks.NETHER_BRICKS.defaultBlockState();
            case 'B' -> com.superbia.ModBlocks.ARTIFICIAL_BEDROCK.get().defaultBlockState();
            default -> null;
        };
    }

    /** 结构是否完整（核心位置由调用方保证正确）。 */
    public static boolean isComplete(Level level, BlockPos core) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    BlockPos pos = core.offset(dx, dy, dz);
                    char c = charAt(dx, dy, dz);
                    if (c == 'C') {
                        if (pos.equals(core)) {
                            continue;
                        }
                        return false;
                    }
                    BlockState expected = blockFor(c);
                    if (expected == null || !level.getBlockState(pos).is(expected.getBlock())) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** 把结构内的方块还原成 N/B（用于解除成形 / 核心被破坏时）。 */
    public static void restore(Level level, BlockPos core) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    char c = charAt(dx, dy, dz);
                    if (c == 'C') {
                        continue;
                    }
                    BlockState expected = blockFor(c);
                    if (expected != null) {
                        level.setBlock(core.offset(dx, dy, dz), expected, 3);
                    }
                }
            }
        }
    }

    /** 整个 3×3×3 是否包含某个位置。 */
    public static boolean contains(BlockPos core, BlockPos pos) {
        return Math.abs(pos.getX() - core.getX()) <= RADIUS
                && Math.abs(pos.getY() - core.getY()) <= RADIUS
                && Math.abs(pos.getZ() - core.getZ()) <= RADIUS;
    }

    /** 距离某个位置最近的可能控制器位置（用于从任意组成方块反查核心）。 */
    public static Iterable<BlockPos> candidateCores(BlockPos from) {
        java.util.List<BlockPos> out = new java.util.ArrayList<>(27);
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    out.add(from.offset(dx, dy, dz));
                }
            }
        }
        return out;
    }

    /**
     * 成形后放置端口（接口方块）的 6 个相对位置：六个面的中心。
     * 依次为 顶、底、北、南、西、东。
     */
    public static final int[][] PORTS = {
            {0, 1, 0}, {0, -1, 0},
            {0, 0, -1}, {0, 0, 1},
            {-1, 0, 0}, {1, 0, 0},
    };

    /** 该相对位置是否是端口位置。 */
    public static boolean isPort(int dx, int dy, int dz) {
        for (int[] p : PORTS) {
            if (p[0] == dx && p[1] == dy && p[2] == dz) {
                return true;
            }
        }
        return false;
    }

    /** 端口位置对应的字符（用于还原成正确方块）。 */
    public static char charForPort(int dx, int dy, int dz) {
        return charAt(dx, dy, dz);
    }
}
