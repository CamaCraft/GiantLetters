package net.camacraft.giantletters.gametest;

import com.mojang.authlib.GameProfile;
import net.camacraft.giantletters.GiantLetters;
import net.camacraft.giantletters.LetterBlock;
import net.camacraft.giantletters.LetterBlockEntity;
import net.camacraft.giantletters.Letters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Shifting by clicks (0.1.8): an empty hand's zones are thirds of the whole letter's face. On a 3x3 letter the middle-left
 * block shifts it left wherever it is clicked, the top-right block up and right, the middle block not at all, and a
 * sneaking click puts it back; the whole letter moves as one. A one-block letter keeps its own face's zones.
 */
@GameTestHolder(GiantLetters.MODID)
@PrefixGameTestTemplate(false)
public final class ShiftZoneTests {
    private static final String PLATFORM = "platform";
    private static final int AIR = 2;

    private ShiftZoneTests() {
    }

    private static BlockState letterState(char ch) {
        Block block = Letters.BLOCKS_BY_GLYPH.entrySet().stream()
                .filter(e -> e.getKey().ch() == ch).findFirst().orElseThrow().getValue().get();
        return block.defaultBlockState().setValue(LetterBlock.FACE, AttachFace.WALL).setValue(LetterBlock.FACING, Direction.NORTH);
    }

    /** A letter reading north (its right is west) on stone south of it; blocks by column (from its left, east) and row. */
    private static BlockPos[][] wallLetter(GameTestHelper helper, int eastX, int y0, int z, int size, char ch) {
        ServerLevel level = helper.getLevel();
        BlockPos[][] cells = new BlockPos[size][size];
        for (int c = 0; c < size; c++) {
            for (int r = 0; r < size; r++) {
                BlockPos pos = helper.absolutePos(new BlockPos(eastX - c, y0 + r, z));
                level.setBlock(pos.south(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(pos, letterState(ch), Block.UPDATE_ALL);
                cells[c][r] = pos;
            }
        }
        return cells;
    }

    private static FakePlayer player(ServerLevel level, boolean sneak) {
        FakePlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.fromString("0b6f3c2e-4d1a-4e8b-9a37-5c2d1e0f7a61"), "[shift test]"));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(sneak);
        return player;
    }

    /** A click on the block's face at ({@code u} along the letter's right, {@code v} up), 0 to 1 within the block. */
    private static InteractionResult click(ServerLevel level, BlockPos pos, double u, double v, boolean sneak) {
        // reading north the letter's right is west: u runs from the block's east side (x + 1) to its west side (x)
        Vec3 at = new Vec3(pos.getX() + 1 - u, pos.getY() + v, pos.getZ() + 15 / 16.0);
        BlockHitResult hit = new BlockHitResult(at, Direction.NORTH, pos, false);
        return level.getBlockState(pos).use(level, player(level, sneak), InteractionHand.MAIN_HAND, hit);
    }

    private static String offsets(ServerLevel level, BlockPos[][] cells) {
        List<String> seen = new ArrayList<>();
        for (BlockPos[] column : cells) {
            for (BlockPos pos : column) {
                String o = level.getBlockEntity(pos) instanceof LetterBlockEntity be ? be.offsetX() + "," + be.offsetY() : "none";
                if (!seen.contains(o)) seen.add(o);
            }
        }
        return String.join(" ", seen);
    }

    @GameTest(template = PLATFORM, timeoutTicks = 60)
    public static void aBigLettersZonesAreThirdsOfTheWholeLetter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos[][] a = wallLetter(helper, 8, AIR, 8, 3, 'A');
        // the middle-left block, clicked on its right edge (toward the middle): left, by the letter's own pixels (3)
        InteractionResult left = click(level, a[0][1], 0.9, 0.5, false);
        if (!left.consumesAction() || !offsets(level, a).equals("-3,0")) {
            helper.fail("a click on the middle-left block gave " + left + " and offsets " + offsets(level, a) + ", expected -3,0 on all nine");
            return;
        }
        // sneaking: back in the centre
        click(level, a[1][1], 0.5, 0.5, true);
        if (!offsets(level, a).equals("0,0")) {
            helper.fail("a sneaking click left offsets " + offsets(level, a));
            return;
        }
        // the top-right block, clicked at its bottom-left corner: up and right
        InteractionResult upRight = click(level, a[2][2], 0.1, 0.1, false);
        if (!upRight.consumesAction() || !offsets(level, a).equals("3,3")) {
            helper.fail("a click on the top-right block gave " + upRight + " and offsets " + offsets(level, a) + ", expected 3,3");
            return;
        }
        // the middle block, even at its left edge: nothing
        InteractionResult middle = click(level, a[1][1], 0.05, 0.5, false);
        InteractionResult middleCentre = click(level, a[1][1], 0.5, 0.5, false);
        if (middle.consumesAction() || middleCentre.consumesAction() || !offsets(level, a).equals("3,3")) {
            helper.fail("clicks on the middle block gave " + middle + " and " + middleCentre + " and offsets " + offsets(level, a) + ", expected 3,3 unchanged");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 60)
    public static void aOneBlockLetterKeepsItsOwnFacesZones(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos[][] b = wallLetter(helper, 14, AIR + 1, 8, 1, 'B');
        BlockPos pos = b[0][0];
        InteractionResult left = click(level, pos, 0.1, 0.5, false);
        if (!left.consumesAction() || !offsets(level, b).equals("-1,0")) {
            helper.fail("a click on the left third gave " + left + " and offset " + offsets(level, b) + ", expected -1,0");
            return;
        }
        InteractionResult middle = click(level, pos, 0.5, 0.5, false);
        if (middle.consumesAction() || !offsets(level, b).equals("-1,0")) {
            helper.fail("a click in the middle gave " + middle + " and offset " + offsets(level, b));
            return;
        }
        InteractionResult corner = click(level, pos, 0.9, 0.9, false);
        if (!corner.consumesAction() || !offsets(level, b).equals("0,1")) {
            helper.fail("a click on the top-right corner gave " + corner + " and offset " + offsets(level, b) + ", expected 0,1");
            return;
        }
        helper.succeed();
    }
}
