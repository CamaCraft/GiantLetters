package net.camacraft.giantletters.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.camacraft.giantletters.LetterBlock;
import net.camacraft.giantletters.LetterBlockEntity;
import net.camacraft.giantletters.LetterFrame;
import net.camacraft.giantletters.LetterGlow;
import net.camacraft.giantletters.SquareCut;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Draws a letter block: its part of the glyph, one pixel off the wall, in its colour; a glowing one full bright
 * with the sign's dark outline when the camera is within 16 blocks per block of its size. The letters of the
 * client's own world are drawn from {@link LetterMeshes} instead (a few static meshes a frame), so this draws only
 * what those leave out: a letter under another mod's transform (on a Valkyrien Skies ship, in a preview level).
 */
public final class LetterRenderer implements BlockEntityRenderer<LetterBlockEntity> {
    /** How far off the wall the glyph sits: on the outer face of the one-pixel plate. */
    public static final float DEPTH = 1.0F / 16.0F;

    public LetterRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(LetterBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof LetterBlock block)) return;
        if (LetterMeshes.claims(be)) return;
        FontGlyphs.Metrics metrics = FontGlyphs.get();
        FontGlyphs.Glyph glyph = metrics.glyph(be.character());
        if (glyph == null) return;
        SquareCut.Tile tile = be.tile();
        Look look = look(be, light);
        boolean outline = look.outline() && outlineVisible(be, tile.size());
        LetterFrame frame = LetterFrame.of(state);
        LetterLight.Field corners = look.world() ? LetterLight.fieldNow(be.getLevel(), be.getBlockPos(), frame, be.offsetX(), be.offsetY()) : null;
        GlyphQuads.drawTile(pose, buffers, metrics, glyph, tile, frame, DEPTH, look.rgb(),
                outline, look.light(), be.offsetX(), be.offsetY(), corners);
    }

    /**
     * How a letter's glyph is drawn: its packed light, its colour, whether with the glow's dark outline, and whether it is
     * lit by the world (then smoothly across its face, {@link LetterLight}) rather than drawn full bright by its glow.
     */
    record Look(int light, int rgb, boolean outline, boolean world) {
    }

    /**
     * How bright the glyph of each step below the top is drawn (0.1.7), as a share of its full colour, full bright.
     * Colorful Lighting lights text from its own light at the glyph and takes only full bright from the vertex, so a
     * step drawn with a raised block light (0.1.7's first try) looked as dark as the letter's own small light left it;
     * full bright with the colour scaled climbs the same with Colorful Lighting and without.
     */
    private static final float[] STEP_SHARE = {0F, 0.40F, 0.60F, 0.80F};

    /**
     * A letter's look by its glow step. Unglowing: the world's light and its colour. The top: full bright with the
     * outline, as glowing sign text. Steps between: full bright with the colour scaled by {@link #STEP_SHARE}; where the
     * world already lights the glyph at least that brightly (by day, or beside a lamp) the world's light and the full
     * colour, so a low step is never darker than an unglowing letter.
     */
    static Look look(LetterBlockEntity be, int worldLight) {
        int rgb = be.color().getTextColor();
        int step = be.glowStep();
        if (step <= 0) return new Look(worldLight, rgb, false, true);
        if (step >= LetterGlow.TOP) return new Look(LightTexture.FULL_BRIGHT, rgb, true, false);
        float share = STEP_SHARE[Math.min(step, STEP_SHARE.length - 1)];
        if (worldBrightness(be.getLevel(), be.getBlockPos()) >= share) return new Look(worldLight, rgb, false, true);
        return new Look(LightTexture.FULL_BRIGHT, scaled(rgb, share), false, false);
    }

    /**
     * How bright the world lights a spot, 0 to 1, as the game's lightmap works it out: the brighter of the block light
     * and the sky light by the sky's darkening (day 1, night 0.2), through the dimension's light curve. The levels are
     * read from the world, not from the packed light: Colorful Lighting packs its coloured light in that value, and its
     * sky and block parts there are not the levels (a step-1 letter at noon was drawn as a dim glow).
     */
    static float worldBrightness(Level level, BlockPos pos) {
        if (level == null) return 0F;
        DimensionType dim = level.dimensionType();
        float sky = level instanceof ClientLevel client ? client.getSkyDarken(1.0F) : 1.0F;
        float fromBlock = LightTexture.getBrightness(dim, level.getBrightness(LightLayer.BLOCK, pos));
        float fromSky = LightTexture.getBrightness(dim, level.getBrightness(LightLayer.SKY, pos)) * sky;
        return Math.max(fromBlock, fromSky);
    }

    private static int scaled(int rgb, float share) {
        int r = Math.round(((rgb >> 16) & 0xFF) * share), g = Math.round(((rgb >> 8) & 0xFF) * share), b = Math.round((rgb & 0xFF) * share);
        return (r << 16) | (g << 8) | b;
    }

    /** The sign rule, scaled by the letter's size: the outline shows within 16 blocks of a one-block letter. */
    private static boolean outlineVisible(LetterBlockEntity be, int size) {
        Entity camera = Minecraft.getInstance().getCameraEntity();
        if (camera == null) return true;
        double reach = 16.0 * size;
        return camera.distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) < reach * reach;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
