package net.camacraft.giantletters.client;

import net.camacraft.giantletters.LetterFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Smooth light on a letter's face (0.1.8), as the game's smooth lighting lights the wall behind it: the light at each corner
 * of a letter block's face is the mean of the four blocks round that corner in the letter's own layer (the block the letter
 * sits in, its two neighbours along the face, and the block across the corner when light can reach it round one of them),
 * and a point of the glyph takes the corners' light by where it lies on the face. Before, every vertex of a block's piece
 * of the glyph had that block's one light, so a big letter in a light that fades along a wall showed a step at every block
 * edge, sharpest under Colorful Lighting, whose coloured light changes from block to block.
 * <p>
 * Both packed forms are read: the game's (block and sky level times 16 in the two halves) and Colorful Lighting's (8 bits
 * of red, green and blue, 4 of sky, the top 4 bits set), which {@code LevelRenderer.getLightColor} answers while it runs
 * and which its shaders decode per vertex. A mean of samples in both forms is taken in Colorful Lighting's, a white block
 * light of level {@code l} being {@code 17 l} in each colour. A sample from a block that light can't be in (a full opaque
 * block) or with no light at all counts as the letter's own block, as in the game's smooth lighting.
 * <p>
 * Flat (one light per block, as before) with the game's Smooth Lighting off, or with
 * {@code -Dgiantletters.smoothLight=false}.
 */
public final class LetterLight {
    private static final boolean ENABLED = !"false".equalsIgnoreCase(System.getProperty("giantletters.smoothLight"));
    /** The top four bits of Colorful Lighting's packed light. */
    private static final int CL_MARK = 0xF0000000;

    private LetterLight() {
    }

    /** Whether letters are lit smoothly now: the switch and the game's own Smooth Lighting option. */
    public static boolean active() {
        if (!ENABLED) return false;
        Minecraft mc = Minecraft.getInstance();
        return mc.options == null || mc.options.ambientOcclusion().get();
    }

    /** One thread's working arrays: nothing is allocated per letter or per vertex. */
    private static final class Scratch {
        final int[] light = new int[9];
        final boolean[] open = new boolean[9];
        final int[] corners = new int[4];
        final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
    }

    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    /**
     * The packed light at the four corners of the face of the letter block at {@code pos}: bottom-left, bottom-right,
     * top-right, top-left along the letter's right and up, in a new array. Null when letters are lit flat.
     */
    public static int[] corners(BlockAndTintGetter level, BlockPos pos, LetterFrame frame) {
        int[] out = new int[4];
        return fill(level, pos, frame, out) ? out : null;
    }

    /**
     * As {@link #corners}, in this thread's own array (no allocation): valid until the thread's next call, for a mesh
     * build or a check that uses it at once. Null when letters are lit flat.
     */
    public static int[] cornersNow(BlockAndTintGetter level, BlockPos pos, LetterFrame frame) {
        int[] out = SCRATCH.get().corners;
        return fill(level, pos, frame, out) ? out : null;
    }

    /** Writes the four corners' light into {@code out}; false (nothing written) when letters are lit flat. */
    private static boolean fill(BlockAndTintGetter level, BlockPos pos, LetterFrame frame, int[] out) {
        if (level == null || !active()) return false;
        Scratch scratch = SCRATCH.get();
        int[] light = scratch.light;
        boolean[] open = scratch.open;
        BlockPos.MutableBlockPos at = scratch.at;
        Direction right = frame.right(), up = frame.up();
        // the letter's own block and the eight round it in its layer, by (du, dv) in -1..1
        for (int dv = -1; dv <= 1; dv++) {
            for (int du = -1; du <= 1; du++) {
                int i = (dv + 1) * 3 + (du + 1);
                if (du == 0 && dv == 0) {
                    light[i] = LevelRenderer.getLightColor(level, pos);
                    open[i] = true;
                    continue;
                }
                at.set(pos).move(right, du).move(up, dv);
                BlockState state = level.getBlockState(at);
                open[i] = !state.isSolidRender(level, at);
                light[i] = open[i] ? LevelRenderer.getLightColor(level, at) : 0;
            }
        }
        out[0] = corner(light, open, -1, -1);
        out[1] = corner(light, open, 1, -1);
        out[2] = corner(light, open, 1, 1);
        out[3] = corner(light, open, -1, 1);
        return true;
    }

    /** One corner's light: the mean of the letter's block, the two along the face toward the corner, and the one across it. */
    private static int corner(int[] light, boolean[] open, int su, int sv) {
        int centre = light[4];
        int a = 4 + su, b = 4 + sv * 3, d = 4 + su + sv * 3;
        int la = usable(light[a], open[a]) ? light[a] : centre;
        int lb = usable(light[b], open[b]) ? light[b] : centre;
        // light reaches the block across the corner only round one of the two beside it
        int ld = (open[a] || open[b]) && usable(light[d], open[d]) ? light[d] : centre;
        return blend(centre, la, lb, ld, 0.25F, 0.25F, 0.25F, 0.25F);
    }

    private static boolean usable(int packed, boolean open) {
        return open && packed != 0 && packed != CL_MARK;
    }

    private static boolean coloured(int packed) {
        return (packed & CL_MARK) == CL_MARK;
    }

    /** The mean of four packed lights, channel by channel, in Colorful Lighting's form if any of them is in it. */
    static int mean(int p0, int p1, int p2, int p3) {
        return blend(p0, p1, p2, p3, 0.25F, 0.25F, 0.25F, 0.25F);
    }

    /**
     * The light at a point of the face, {@code u} along the letter's right and {@code v} up from the face's bottom-left
     * corner (held to 0..1), from the four corners by where it lies.
     */
    public static int at(int[] corners, float u, float v) {
        float x = Math.max(0F, Math.min(1F, u)), y = Math.max(0F, Math.min(1F, v));
        return blend(corners[0], corners[1], corners[2], corners[3], (1 - x) * (1 - y), x * (1 - y), x * y, (1 - x) * y);
    }

    /** Four packed lights weighed channel by channel, in Colorful Lighting's form if any of them is in it. */
    private static int blend(int p0, int p1, int p2, int p3, float w0, float w1, float w2, float w3) {
        if (coloured(p0) || coloured(p1) || coloured(p2) || coloured(p3)) {
            float r = w0 * red(p0) + w1 * red(p1) + w2 * red(p2) + w3 * red(p3);
            float g = w0 * green(p0) + w1 * green(p1) + w2 * green(p2) + w3 * green(p3);
            float b = w0 * blue(p0) + w1 * blue(p1) + w2 * blue(p2) + w3 * blue(p3);
            float sky = w0 * sky(p0) + w1 * sky(p1) + w2 * sky(p2) + w3 * sky(p3);
            return clamp(Math.round(r), 255) | clamp(Math.round(g), 255) << 8 | clamp(Math.round(sky), 15) << 16
                    | clamp(Math.round(b), 255) << 20 | CL_MARK;
        }
        float block = w0 * (p0 & 0xFFFF) + w1 * (p1 & 0xFFFF) + w2 * (p2 & 0xFFFF) + w3 * (p3 & 0xFFFF);
        float sky = w0 * ((p0 >>> 16) & 0xFFFF) + w1 * ((p1 >>> 16) & 0xFFFF) + w2 * ((p2 >>> 16) & 0xFFFF) + w3 * ((p3 >>> 16) & 0xFFFF);
        return clamp(Math.round(sky), 240) << 16 | clamp(Math.round(block), 240);
    }

    // a channel of either form: Colorful Lighting's 8 bits of colour and 4 of sky, or the game's white block light of its level

    private static float red(int p) {
        return coloured(p) ? p & 0xFF : (p & 0xFFFF) / 16F * 17F;
    }

    private static float green(int p) {
        return coloured(p) ? (p >>> 8) & 0xFF : (p & 0xFFFF) / 16F * 17F;
    }

    private static float blue(int p) {
        return coloured(p) ? (p >>> 20) & 0xFF : (p & 0xFFFF) / 16F * 17F;
    }

    private static float sky(int p) {
        return coloured(p) ? (p >>> 16) & 0xF : ((p >>> 16) & 0xFFFF) / 16F;
    }

    private static int clamp(int v, int max) {
        return v < 0 ? 0 : Math.min(v, max);
    }

    /** One number for four corners' light, to tell when a built letter's light changed (0 for flat). */
    public static int key(int[] corners) {
        return corners == null ? 0 : java.util.Arrays.hashCode(corners);
    }
}
