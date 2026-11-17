package net.camacraft.giantletters.gametest;

import com.mojang.authlib.GameProfile;
import net.camacraft.giantletters.GiantLetters;
import net.camacraft.giantletters.LetterBlock;
import net.camacraft.giantletters.LetterBlockEntity;
import net.camacraft.giantletters.LetterGlow;
import net.camacraft.giantletters.Letters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * Glow steps (0.1.7): glow ink raises a letter's glow one step per ink up to {@link LetterGlow#TOP}, the top takes no
 * more, sneaking with an ink sac steps it down and keeps the colour, a plain ink sac blackens it and clears the glow, a
 * letter that glowed before steps existed glows at the top, and the blocks' states are as many as before.
 */
@GameTestHolder(GiantLetters.MODID)
@PrefixGameTestTemplate(false)
public final class GlowStepTests {
    private static final String PLATFORM = "platform";
    /** The platform's first air layer (its floor is y = 1). */
    private static final int AIR = 2;

    private GlowStepTests() {
    }

    /** A wall letter at {@code rel} reading north, on a stone block south of it. */
    private static BlockPos wallLetter(GameTestHelper helper, BlockPos rel, char ch) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(rel);
        level.setBlock(pos.south(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos, letterState(ch), Block.UPDATE_ALL);
        return pos;
    }

    private static BlockState letterState(char ch) {
        Block block = Letters.BLOCKS_BY_GLYPH.entrySet().stream()
                .filter(e -> e.getKey().ch() == ch).findFirst().orElseThrow().getValue().get();
        return block.defaultBlockState().setValue(LetterBlock.FACE, AttachFace.WALL).setValue(LetterBlock.FACING, Direction.NORTH);
    }

    private static FakePlayer player(ServerLevel level, ItemStack stack, boolean sneak) {
        FakePlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.fromString("6c1f2e7a-0d3b-4a51-9c7e-3f2a1b0c9d8e"), "[glow test]"));
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.setShiftKeyDown(sneak);
        return player;
    }

    private static InteractionResult use(ServerLevel level, BlockPos pos, FakePlayer player) {
        BlockState state = level.getBlockState(pos);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        return state.use(level, player, InteractionHand.MAIN_HAND, hit);
    }

    private static int step(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof LetterBlockEntity be ? be.glowStep() : -1;
    }

    private static int emission(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getLightEmission(level, pos);
    }

    @GameTest(template = PLATFORM, timeoutTicks = 60)
    public static void eachGlowInkRaisesTheGlowOneStepToTheTop(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = wallLetter(helper, new BlockPos(4, AIR, 4), 'A');
        ItemStack ink = new ItemStack(Items.GLOW_INK_SAC, 6);
        FakePlayer player = player(level, ink, false);
        int top = LetterGlow.light(LetterGlow.TOP);
        int lastLight = 0;
        for (int i = 1; i <= LetterGlow.TOP; i++) {
            InteractionResult r = use(level, pos, player);
            if (!r.consumesAction()) { helper.fail("glow ink " + i + " was refused (" + r + ")"); return; }
            if (step(level, pos) != i) { helper.fail("after " + i + " glow ink the step is " + step(level, pos)); return; }
            if (ink.getCount() != 6 - i) { helper.fail("after " + i + " glow ink " + ink.getCount() + " are left, not " + (6 - i)); return; }
            if (!level.getBlockState(pos).getValue(LetterBlock.GLOWING)) { helper.fail("the letter doesn't glow at step " + i); return; }
            int light = emission(level, pos);
            if (light != LetterGlow.light(i) || light < lastLight) { helper.fail("step " + i + " gives " + light + " (expected " + LetterGlow.light(i) + ", rising)"); return; }
            lastLight = light;
        }
        if (lastLight != top) { helper.fail("the top step gives " + lastLight + ", not the configured " + top); return; }
        InteractionResult more = use(level, pos, player);
        if (more.consumesAction() || ink.getCount() != 6 - LetterGlow.TOP || step(level, pos) != LetterGlow.TOP) {
            helper.fail("the top took more ink (" + more + ", " + ink.getCount() + " left, step " + step(level, pos) + ")");
            return;
        }
        // the light the world holds follows the step (the engine runs a few ticks later)
        helper.runAfterDelay(10, () -> {
            int held = level.getBrightness(LightLayer.BLOCK, pos);
            if (held != top) helper.fail("the world's block light at the letter is " + held + ", not " + top);
            else helper.succeed();
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 60)
    public static void sneakingWithAnInkSacStepsDownAndAPlainInkSacClears(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = wallLetter(helper, new BlockPos(8, AIR, 4), 'B');
        if (level.getBlockEntity(pos) instanceof LetterBlockEntity be) be.setColor(DyeColor.RED);
        FakePlayer glower = player(level, new ItemStack(Items.GLOW_INK_SAC, 3), false);
        for (int i = 0; i < 3; i++) use(level, pos, glower);
        if (step(level, pos) != 3) { helper.fail("three glow ink gave step " + step(level, pos)); return; }

        ItemStack sacs = new ItemStack(Items.INK_SAC, 4);
        FakePlayer sneaker = player(level, sacs, true);
        // the game skips a block's use while sneaking with an item; the letter's listener lets it through
        PlayerInteractEvent.RightClickBlock event = ForgeHooks.onRightClickBlock(sneaker, InteractionHand.MAIN_HAND, pos,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
        if (event.getUseBlock() != Event.Result.ALLOW) { helper.fail("sneaking with an ink sac doesn't reach the letter (" + event.getUseBlock() + ")"); return; }
        use(level, pos, sneaker);
        if (step(level, pos) != 2 || sacs.getCount() != 3) { helper.fail("a sneaking ink sac gave step " + step(level, pos) + ", " + sacs.getCount() + " sacs left"); return; }
        if (!(level.getBlockEntity(pos) instanceof LetterBlockEntity be) || be.color() != DyeColor.RED) { helper.fail("a sneaking ink sac changed the colour"); return; }
        use(level, pos, sneaker);
        use(level, pos, sneaker);
        if (step(level, pos) != 0 || level.getBlockState(pos).getValue(LetterBlock.GLOWING) || emission(level, pos) != 0) {
            helper.fail("stepping down from 1 left step " + step(level, pos) + ", glowing " + level.getBlockState(pos).getValue(LetterBlock.GLOWING));
            return;
        }
        InteractionResult none = use(level, pos, sneaker);
        if (none.consumesAction() || sacs.getCount() != 1) { helper.fail("a sneaking ink sac on an unlit letter was used (" + sacs.getCount() + " left)"); return; }

        // a plain ink sac is the sign rule: black, and the glow gone
        glower.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLOW_INK_SAC, 2));
        use(level, pos, glower);
        use(level, pos, glower);
        FakePlayer plain = player(level, new ItemStack(Items.INK_SAC, 1), false);
        use(level, pos, plain);
        if (step(level, pos) != 0 || !(level.getBlockEntity(pos) instanceof LetterBlockEntity done) || done.color() != DyeColor.BLACK) {
            helper.fail("a plain ink sac left step " + step(level, pos));
            return;
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 40)
    public static void aLetterThatGlowedBeforeStepsGlowsAtTheTop(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(12, AIR, 4));
        level.setBlock(pos.south(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        // as a 0.1.6 world holds it: the glowing state, and a block entity tag without a step, loaded as a chunk loads it
        level.setBlock(pos, letterState('C').setValue(LetterBlock.GLOWING, true), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(pos) instanceof LetterBlockEntity old)) { helper.fail("no block entity"); return; }
        CompoundTag tag = old.saveWithoutMetadata();
        tag.remove("Glow");
        old.load(tag);
        if (step(level, pos) != LetterGlow.TOP) { helper.fail("an old glowing letter reads step " + step(level, pos)); return; }
        if (emission(level, pos) != LetterGlow.light(LetterGlow.TOP)) { helper.fail("an old glowing letter gives " + emission(level, pos)); return; }
        ItemStack ink = new ItemStack(Items.GLOW_INK_SAC, 1);
        InteractionResult r = use(level, pos, player(level, ink, false));
        if (r.consumesAction() || ink.getCount() != 1) { helper.fail("an old glowing letter took glow ink"); return; }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 40)
    public static void aBigLetterGlowsAsOne(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // a 2x2 square of one letter is one big letter
        List<BlockPos> blocks = List.of(new BlockPos(4, AIR, 10), new BlockPos(5, AIR, 10), new BlockPos(4, AIR + 1, 10), new BlockPos(5, AIR + 1, 10));
        for (BlockPos rel : blocks) wallLetter(helper, rel, 'D');
        BlockPos first = helper.absolutePos(blocks.get(0));
        ItemStack ink = new ItemStack(Items.GLOW_INK_SAC, 2);
        FakePlayer player = player(level, ink, false);
        use(level, first, player);
        use(level, first, player);
        for (BlockPos rel : blocks) {
            BlockPos pos = helper.absolutePos(rel);
            if (step(level, pos) != 2) { helper.fail("a block of the big letter is at step " + step(level, pos)); return; }
        }
        if (ink.getCount() != 0) { helper.fail("the big letter used " + (2 - ink.getCount()) + " ink, not 2"); return; }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 20)
    public static void theBlockStatesAreAsManyAsBefore(GameTestHelper helper) {
        // face 3 x facing 4 x waterlogged 2 x single 2 x glowing 2, as in 0.1.6: the step is not a block state
        for (var entry : Letters.BLOCKS_BY_GLYPH.entrySet()) {
            int states = entry.getValue().get().getStateDefinition().getPossibleStates().size();
            if (states != 96) { helper.fail(entry.getKey().id() + " has " + states + " block states, not 96"); return; }
        }
        helper.succeed();
    }
}
