package net.camacraft.giantletters;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How brightly a letter glows (0.1.7): each glow ink raises it one step, from a dim first step to {@link #TOP}, today's
 * full glow (full bright, with the sign's outline). The step lives in the block entity, beside the colour, so the
 * block's states are as before: {@code glowing} still says whether the letter gives light at all.
 *
 * <p>The light engines ask for a block's light on their own threads, where {@code Level.getBlockEntity} answers
 * nothing on a server, and some (Colorful Lighting's) ask through a block getter of their own that names no level.
 * So each side's letters put their step in a map per level here, and the client's also in one map of its own, which
 * {@link LetterBlock#getLightEmission} reads.
 *
 * <ul>
 *   <li>No entry (the block entity hasn't loaded yet): the top step, what a glowing letter was before 0.1.7.</li>
 *   <li>An entry of 0 under a glowing block: the block's state has arrived and its block entity's step not yet, which
 *   happens only on a client between the two updates of a letter's first glow ink: step 1.</li>
 *   <li>Otherwise the block entity's step. A letter that glowed before 0.1.7 is given the top step as it loads.</li>
 * </ul>
 */
public final class LetterGlow {
    /** The number of steps; the top one is the full glow of 0.1.6 and before. */
    public static final int TOP = 4;

    /** Per level: block position -> the block entity's step (0 to {@link #TOP}). */
    private static final Map<Level, ConcurrentHashMap<Long, Integer>> STEPS = Collections.synchronizedMap(new WeakHashMap<>());
    /** The client's own level's steps, for a light engine that asks through a getter that names no level. */
    private static final ConcurrentHashMap<Long, Integer> CLIENT_STEPS = new ConcurrentHashMap<>();
    /** The client level {@link #CLIENT_STEPS} holds, so a new world starts it empty. */
    private static volatile Level clientLevel;

    private LetterGlow() {
    }

    /** The light a letter at this step gives: the configured top light scaled by the step, never 0 while the top is above 0. */
    public static int light(int step) {
        if (step <= 0) return 0;
        int top = Config.glowLightLevel();
        if (step >= TOP) return top;
        return (int) Math.ceil(top * step / (double) TOP);
    }

    /** The step of the letter at {@code pos} (0 when it doesn't glow), from any thread. */
    public static int stepAt(BlockGetter getter, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof LetterBlock) || !state.getValue(LetterBlock.GLOWING)) return 0;
        Level level = getter instanceof Level l ? l : getter instanceof LevelChunk chunk ? chunk.getLevel() : null;
        Integer step;
        if (level != null) {
            ConcurrentHashMap<Long, Integer> steps = STEPS.get(level);
            step = steps == null ? null : steps.get(pos.asLong());
        } else {
            step = CLIENT_STEPS.get(pos.asLong());
        }
        if (step == null) return TOP;
        return step <= 0 ? 1 : step;
    }

    /** A letter's step as its block entity loads or changes (0 for none). */
    static void put(Level level, BlockPos pos, int step) {
        if (level == null) return;
        STEPS.computeIfAbsent(level, l -> new ConcurrentHashMap<>()).put(pos.asLong(), step);
        if (level.isClientSide) {
            if (clientLevel != level) {
                clientLevel = level;
                CLIENT_STEPS.clear();
            }
            CLIENT_STEPS.put(pos.asLong(), step);
        }
    }

    /** A letter block entity going away. */
    static void forget(Level level, BlockPos pos) {
        if (level == null) return;
        ConcurrentHashMap<Long, Integer> steps = STEPS.get(level);
        if (steps != null) steps.remove(pos.asLong());
        if (level.isClientSide && clientLevel == level) CLIENT_STEPS.remove(pos.asLong());
    }
}
