package net.camacraft.giantletters;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.GlowInkSacItem;
import net.minecraft.world.item.InkSacItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * One letter on a wall, floor or ceiling: a one-pixel plate against the face it hangs on, nothing to collide with,
 * the glyph drawn by {@code client.LetterRenderer}. {@code FACE} and {@code FACING} say which way it reads
 * ({@link LetterFrame}); {@code single} (placed while sneaking) keeps it out of any bigger letter, as a sneak-placed
 * chest stays single; {@code glowing} is the glow ink, a block state so a glowing letter can give light.
 * The colour and the glow's step ({@link LetterGlow}) live in the block entity. Dye, glow ink and an ink sac work as
 * on a sign, on the whole letter.
 */
public class LetterBlock extends FaceAttachedHorizontalDirectionalBlock implements EntityBlock, SimpleWaterloggedBlock {
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final BooleanProperty SINGLE = BooleanProperty.create("single");
    public static final BooleanProperty GLOWING = BooleanProperty.create("glowing");

    private final Letters.Glyph glyph;

    public LetterBlock(Letters.Glyph glyph, Properties properties) {
        super(properties);
        this.glyph = glyph;
        registerDefaultState(stateDefinition.any()
                .setValue(FACE, AttachFace.WALL)
                .setValue(FACING, Direction.NORTH)
                .setValue(WATERLOGGED, false)
                .setValue(SINGLE, false)
                .setValue(GLOWING, false));
    }

    public Letters.Glyph glyph() {
        return glyph;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE, FACING, WATERLOGGED, SINGLE, GLOWING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        if (state == null) return null;
        boolean water = context.getLevel().getFluidState(context.getClickedPos()).getType() == Fluids.WATER;
        return state.setValue(WATERLOGGED, water).setValue(SINGLE, context.isSecondaryUseActive());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return LetterFrame.of(state).plate();
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    /**
     * A glowing letter gives the configured light ({@link Config#glowLightLevel()}) at its top step and less below it
     * ({@link LetterGlow#light}), every block of a big one. The step is read from {@link LetterGlow}'s map, since the
     * light engine asks on its own thread.
     */
    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(GLOWING) ? LetterGlow.light(LetterGlow.stepAt(level, pos, state)) : 0;
    }

    /**
     * Sneaking with an ink sac on a letter steps its glow down (0.1.7). The game skips a block's own use while its
     * player sneaks with an item in hand, so the use is let through here for that one case.
     */
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isSecondaryUseActive()) return;
        if (!(event.getItemStack().getItem() instanceof InkSacItem)) return;
        if (!(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof LetterBlock)) return;
        event.setUseBlock(Event.Result.ALLOW);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LetterBlockEntity(pos, state);
    }

    /** A letter renamed in an anvil to one character places that character. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        int custom = LetterItem.customCharacter(stack);
        if (custom != 0 && level.getBlockEntity(pos) instanceof LetterBlockEntity be) be.setCharacter(custom);
    }

    /** Pick block gives the letter back with its custom character as its name. */
    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        ItemStack stack = super.getCloneItemStack(level, pos, state);
        if (level.getBlockEntity(pos) instanceof LetterBlockEntity be && be.hasCustomCharacter()) stack.setHoverName(be.getCustomName());
        return stack;
    }

    /**
     * The sign rules, on the whole letter this block is part of: a dye colours it (one dye, however big the letter),
     * glow ink makes it glow one step brighter (0.1.7: {@link LetterGlow#TOP} steps, one ink each), an ink sac makes
     * it black and takes the glow away, and an ink sac while sneaking steps the glow down one and keeps the colour.
     * Nothing happens, and nothing is used up, when the letter already is as asked.
     */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.getAbilities().mayBuild) return InteractionResult.PASS;
        if (stack.isEmpty()) return hand == InteractionHand.MAIN_HAND ? shift(state, level, pos, player, hit) : InteractionResult.PASS;
        Item item = stack.getItem();
        boolean glow = item instanceof GlowInkSacItem;
        boolean ink = item instanceof InkSacItem;
        boolean dimmer = ink && player.isSecondaryUseActive();
        DyeColor dye = item instanceof DyeItem d ? d.getDyeColor() : ink && !dimmer ? DyeColor.BLACK : null;
        if (dye == null && !glow && !dimmer) return InteractionResult.PASS;
        if (!mayLookUpLetter(level, player)) return InteractionResult.PASS;

        List<BlockPos> letter = LetterGroups.square(level, pos);
        // the letter's step is its brightest block's: a letter grown from glowing and plain blocks evens out at one step
        int current = 0;
        for (BlockPos p : letter) {
            if (level.getBlockEntity(p) instanceof LetterBlockEntity be) current = Math.max(current, be.glowStep());
        }
        // the step every block of the letter is to have, or -1 to leave each as it is (a dye)
        int target = glow ? Math.min(LetterGlow.TOP, current + 1) : dimmer ? Math.max(0, current - 1) : ink ? 0 : -1;
        boolean changes = false;
        for (BlockPos p : letter) {
            if (!(level.getBlockEntity(p) instanceof LetterBlockEntity be)) continue;
            if (dye != null && be.color() != dye) changes = true;
            if (target >= 0 && be.glowStep() != target) changes = true;
        }
        if (!changes) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;

        for (BlockPos p : letter) {
            BlockState s = level.getBlockState(p);
            if (!(s.getBlock() instanceof LetterBlock) || !(level.getBlockEntity(p) instanceof LetterBlockEntity be)) continue;
            if (dye != null) be.setColor(dye);
            if (target < 0) continue;
            // the step first, so the light engine reads it when the block's glowing state changes
            be.setGlowStep(target);
            boolean wantGlow = target > 0;
            if (s.getValue(GLOWING) != wantGlow) level.setBlock(p, s.setValue(GLOWING, wantGlow), Block.UPDATE_ALL);
        }
        SoundEvent sound = glow ? SoundEvents.GLOW_INK_SAC_USE : ink ? SoundEvents.INK_SAC_USE : SoundEvents.DYE_USE;
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
        if (!player.isCreative()) stack.shrink(1);
        player.awardStat(Stats.ITEM_USED.get(item));
        level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, state));
        return InteractionResult.CONSUME;
    }

    /** Server ticks between two clicks of one player that look their whole letter up, and how many are taken at once before that spacing holds. */
    private static final int CLICK_SPACING_TICKS = 2, CLICK_BURST = 4;
    /** {@code -Dgiantletters.clickLimit=false} takes every click, as before 0.1.6 (the pack harness clicks many times in one tick). */
    private static final boolean CLICK_LIMIT = !"false".equals(System.getProperty("giantletters.clickLimit"));
    /** Server: the server tick each player's next such click is due by that spacing; weak, so a player who left is forgotten. */
    private static final Map<Player, Integer> CLICK_MARKS = new WeakHashMap<>();

    /**
     * Whether this click may look up the whole letter it hit, which walks the letter's region ({@link LetterGroups},
     * up to {@value LetterGroups#CELL_BUDGET} blocks). The server took such clicks as fast as a client sent them,
     * each one a walk over every plate of a region of a few thousand. A player holding the button clicks every four
     * ticks, once for each hand at most; a click over the limit does nothing. Machines' players ({@link FakePlayer})
     * send no packets and are not counted, nor is the client's own side of a click.
     */
    private static boolean mayLookUpLetter(Level level, Player player) {
        if (!CLICK_LIMIT || level.isClientSide || player instanceof FakePlayer) return true;
        MinecraftServer server = level.getServer();
        if (server == null) return true;
        int now = server.getTickCount();
        // each click taken moves the player's mark on by the spacing; a mark too far ahead of now is a spent burst
        int mark = Math.max(CLICK_MARKS.getOrDefault(player, now), now);
        if (mark - now > CLICK_SPACING_TICKS * (CLICK_BURST - 1)) return false;
        CLICK_MARKS.put(player, mark + CLICK_SPACING_TICKS);
        return true;
    }

    /** The most a letter shifts each way, in sixteenths of a block per block of its size. */
    private static final int MAX_SHIFT = 8;

    /**
     * An empty hand shifts the letter toward the side of its face that was clicked (a chiseled bookshelf picks its slot
     * the same way): the letter's whole face is a 3x3 of zones, the outer ones move the whole letter one pixel that way
     * (a corner both ways; the middle does nothing), and a sneaking click puts it back in the centre. A big letter moves
     * by its own pixels and up to half of its blocks each way, so a letter can be slid into its neighbour's space to
     * close a gap. Since 0.1.8 the zones are thirds of the whole letter, not of each block's face: on a 3x3 letter the
     * middle-left block shifts it left wherever it is clicked, the top-right block up and right, the middle block not at
     * all (before, every block of a big letter had nine tiny zones of its own). A one-block letter is as before.
     */
    private InteractionResult shift(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        LetterFrame frame = LetterFrame.of(state);
        Vec3 local = hit.getLocation().subtract(Vec3.atLowerCornerOf(pos));
        double u = Mth.clamp(frame.across(local), 0.0, 1.0), v = Mth.clamp(frame.upward(local), 0.0, 1.0);
        boolean centre = player.isShiftKeyDown();
        // a letter made single stands alone: its zones are its own face's, known before anything is looked up
        if (!centre && state.getValue(SINGLE) && zone(u) == 0 && zone(v) == 0) return InteractionResult.PASS;
        if (!mayLookUpLetter(level, player)) return InteractionResult.PASS;
        Map<BlockPos, SquareCut.Tile> tiles = LetterGroups.tiles(level, pos);
        SquareCut.Tile mine = tiles.getOrDefault(pos, SquareCut.Tile.SINGLE);
        int size = Math.max(1, mine.size());
        // where the click lies on the whole letter's face, 0 to 1 along its right and up
        int dx = zone((mine.column() + u) / size), dy = zone((mine.row() + v) / size);
        if (!centre && dx == 0 && dy == 0) return InteractionResult.PASS;
        List<BlockPos> letter = LetterGroups.square(level, pos, tiles);
        int step = size, max = MAX_SHIFT * size;
        boolean changes = false;
        for (BlockPos p : letter) {
            if (!(level.getBlockEntity(p) instanceof LetterBlockEntity be)) continue;
            int x = centre ? 0 : Mth.clamp(be.offsetX() + dx * step, -max, max);
            int y = centre ? 0 : Mth.clamp(be.offsetY() + dy * step, -max, max);
            if (x != be.offsetX() || y != be.offsetY()) changes = true;
        }
        if (!changes) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        for (BlockPos p : letter) {
            if (!(level.getBlockEntity(p) instanceof LetterBlockEntity be)) continue;
            be.setOffset(centre ? 0 : Mth.clamp(be.offsetX() + dx * step, -max, max), centre ? 0 : Mth.clamp(be.offsetY() + dy * step, -max, max));
        }
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 1.0F, 1.0F);
        level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, state));
        return InteractionResult.CONSUME;
    }

    /** Which third of the face a point 0 to 1 across it lies in: -1, 0 or 1. */
    private static int zone(double t) {
        return t < 1.0 / 3 ? -1 : t > 2.0 / 3 ? 1 : 0;
    }
}
