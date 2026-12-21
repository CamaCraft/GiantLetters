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
 * of a letter block's face is the mean of the four blocks round that corner in the letter's own layer that hold light and
 * aren't solid, and a point of the glyph takes the corners' light by where it lies on the face. A letter shifted along its
 * face (0.1.9) is lit by the blocks its pieces lie over ({@link Field}), so a shifted letter has no seam where its pieces
 * cross a block edge. Before, every vertex of a block's piece
 * of the glyph had that block's one light, so a big letter in a light that fades along a wall showed a step at every block
 * edge, sharpest under Colorful Lighting, whose coloured light changes from block to block.
 * <p>
 * Both packed forms are read: the game's (block and sky level times 16 in the two halves) and Colorful Lighting's (8 bits
 * of red, green and blue, 4 of sky, the top 4 bits set), which {@code LevelRenderer.getLightColor} answers while it runs
 * and which its shaders decode per vertex. A mean of samples in both forms is taken in Colorful Lighting's, a white block
 * light of level {@code l} being {@code 17 l} in each colour. A sample from a block that light can't be in (a full opaque
 * block) or with no light at all is left out of the mean.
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
        final int[] light = new int[16];
        final boolean[] open = new boolean[16];
        final int[] corners = new int[4];
        final Field field = new Field();
        final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
    }

    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    /**
     * The smooth light over the part of a letter's layer a block's piece of the glyph covers (0.1.9): the light at the nine
     * block corners {@code (bx + i, by + j)}, {@code i, j} 0 to 2, in blocks along the letter's right and up from the letter
     * block's bottom-left corner. A letter that isn't shifted lies on its own block ({@code bx = by = 0}); one shifted along
     * its face reaches into the next blocks, and its piece is lit by the blocks it lies over. A corner's light is the same
     * whichever block asks for it ({@link #corner}), so the pieces of neighbouring blocks meet with the same light.
     */
    public static final class Field {
        int bx, by;
        final int[] c = new int[9];

        /** One number for the field, to tell when a built letter's light changed. */
        int key() {
            return 31 * (31 * java.util.Arrays.hashCode(c) + bx) + by;
        }
    }

    /**
     * The packed light at the four corners of the face of the letter block at {@code pos}: bottom-left, bottom-right,
     * top-right, top-left along the letter's right and up, in a new array. Null when letters are lit flat.
     */
    public static int[] corners(BlockAndTintGetter level, BlockPos pos, LetterFrame frame) {
        Field field = fieldNow(level, pos, frame, 0, 0);
        if (field == null) return null;
        return new int[]{field.c[0], field.c[1], field.c[4], field.c[3]};
    }

    /**
     * As {@link #corners}, in this thread's own array (no allocation): valid until the thread's next call, for a mesh
     * build or a check that uses it at once. Null when letters are lit flat.
     */
    public static int[] cornersNow(BlockAndTintGetter level, BlockPos pos, LetterFrame frame) {
        Field field = fieldNow(level, pos, frame, 0, 0);
        if (field == null) return null;
        int[] out = SCRATCH.get().corners;
        out[0] = field.c[0];
        out[1] = field.c[1];
        out[2] = field.c[4];
        out[3] = field.c[3];
        return out;
    }

    /**
     * The light over the blocks the piece of the letter block at {@code pos} covers when the glyph is shifted {@code shiftX}
     * right and {@code shiftY} up in sixteenths of a block, in this thread's own field (valid until the thread's next call).
     * Null when letters are lit flat.
     */
    public static Field fieldNow(BlockAndTintGetter level, BlockPos pos, LetterFrame frame, int shiftX, int shiftY) {
        if (level == null || !active()) return null;
        Scratch scratch = SCRATCH.get();
        Field field = scratch.field;
        field.bx = Math.floorDiv(shiftX, 16);
        field.by = Math.floorDiv(shiftY, 16);
        int[] light = scratch.light;
        boolean[] open = scratch.open;
        BlockPos.MutableBlockPos at = scratch.at;
        Direction right = frame.right(), up = frame.up();
        // the 4x4 blocks of the letter's layer round the corners: (bx - 1 .. bx + 2, by - 1 .. by + 2)
        for (int j = 0; j < 4; j++) {
            for (int i = 0; i < 4; i++) {
                int k = i + j * 4;
                at.set(pos).move(right, field.bx - 1 + i).move(up, field.by - 1 + j);
                BlockState state = level.getBlockState(at);
                open[k] = !state.isSolidRender(level, at);
                light[k] = open[k] ? LevelRenderer.getLightColor(level, at) : 0;
            }
        }
        for (int j = 0; j < 3; j++) {
            for (int i = 0; i < 3; i++) field.c[i + j * 3] = corner(light, open, i + j * 4);
        }
        return field;
    }

    /**
     * One corner's light from the four blocks round it (the 2x2 of the 4x4 window whose lower-left block is {@code k}): the
     * mean of those that hold light and aren't solid. It depends on the four blocks alone, not on which of them asks, so
     * every block (and every shifted piece) that shares the corner lights it the same; before 0.1.9 a block put its own
     * light in for an unusable neighbour, and two neighbours beside a solid block or a dark one disagreed at their edge.
     */
    private static int corner(int[] light, boolean[] open, int k) {
        int a = k, b = k + 1, c = k + 4, d = k + 5;
        float w0 = usable(light[a], open[a]) ? 1 : 0, w1 = usable(light[b], open[b]) ? 1 : 0;
        float w2 = usable(light[d], open[d]) ? 1 : 0, w3 = usable(light[c], open[c]) ? 1 : 0;
        float n = w0 + w1 + w2 + w3;
        if (n == 0) return 0;
        return blend(light[a], light[b], light[d], light[c], w0 / n, w1 / n, w2 / n, w3 / n);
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

    /**
     * The light at a point {@code (u, v)} of the letter's layer, in blocks along its right and up from the letter block's
     * bottom-left corner, from the corners of the block it lies over (held to the field's blocks).
     */
    public static int at(Field field, float u, float v) {
        int i = Math.max(0, Math.min(1, (int) Math.floor(u) - field.bx));
        int j = Math.max(0, Math.min(1, (int) Math.floor(v) - field.by));
        float x = Math.max(0F, Math.min(1F, u - field.bx - i)), y = Math.max(0F, Math.min(1F, v - field.by - j));
        int[] c = field.c;
        int k = i + j * 3;
        return blend(c[k], c[k + 1], c[k + 4], c[k + 3], (1 - x) * (1 - y), x * (1 - y), x * y, (1 - x) * y);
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

    /** One number for a field's light, to tell when a built letter's light changed (0 for flat). */
    public static int key(Field field) {
        return field == null ? 0 : field.key();
    }
}
