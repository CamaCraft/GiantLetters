package net.camacraft.giantletters;

import net.camacraft.giantletters.client.LetterLightColors;
import net.camacraft.giantletters.client.LetterMeshes;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Nameable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * A letter's colour (white until dyed, saved and sent as a sign's is), the character it shows when it isn't the
 * block's own (a letter renamed in an anvil to one character: {@link #character()}, given back as the dropped
 * item's name through the loot table's {@code copy_name}), and, on the client only, its place in the bigger letter
 * it is part of ({@link #tile()}), worked out from the blocks round it by {@link LetterGroups} and kept until a
 * letter block appears or disappears next to the region. The client also tells Colorful Lighting the colour.
 */
public class LetterBlockEntity extends BlockEntity implements Nameable {
    private DyeColor color = DyeColor.WHITE;
    /** A custom character (a code point), or 0 for the block's own. */
    private int character;
    /** How far the glyph is shifted along the face, in sixteenths of a block, right and up (a click on the letter's side). */
    private int offsetX, offsetY;
    /** The glow ink's step (0.1.7: 1 to {@link LetterGlow#TOP}), or 0 when not recorded: a glowing letter then glows at the top. */
    private int glow;

    // client: the cached square and the cell's place in it
    private SquareCut.Tile tile = SquareCut.Tile.SINGLE;
    private boolean tileDirty = true;

    public LetterBlockEntity(BlockPos pos, BlockState state) {
        super(Letters.BLOCK_ENTITY.get(), pos, state);
    }

    public DyeColor color() {
        return color;
    }

    /** Sets the colour and tells the clients (the server's side of a dye). */
    public void setColor(DyeColor color) {
        if (this.color == color) return;
        this.color = color;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /** The character this letter shows: its custom one, or the block's own. */
    public int character() {
        if (character != 0) return character;
        return getBlockState().getBlock() instanceof LetterBlock block ? block.glyph().ch() : '?';
    }

    public boolean hasCustomCharacter() {
        return character != 0;
    }

    /** Sets a custom character (0 for the block's own) and tells the clients. */
    public void setCharacter(int codePoint) {
        if (this.character == codePoint) return;
        this.character = codePoint;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /** The glyph's shift right along the face, in sixteenths of a block. */
    public int offsetX() {
        return offsetX;
    }

    /** The glyph's shift up along the face, in sixteenths of a block. */
    public int offsetY() {
        return offsetY;
    }

    /** Sets the shift and tells the clients. */
    public void setOffset(int x, int y) {
        if (offsetX == x && offsetY == y) return;
        offsetX = x;
        offsetY = y;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /**
     * How brightly this letter glows: 0 when its block doesn't glow, else its step. A glowing block whose step is still
     * 0 is a client's letter between its first glow ink's two updates (the state comes first): step 1.
     */
    public int glowStep() {
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof LetterBlock) || !state.getValue(LetterBlock.GLOWING)) return 0;
        return glow > 0 ? glow : 1;
    }

    /**
     * Sets the step the glow ink gave (0 for none) ahead of the block's {@code glowing} state, which the caller sets
     * when it changes; a letter that keeps glowing at another step is relit here, since no block state changes.
     */
    public void setGlowStep(int step) {
        step = Math.max(0, Math.min(LetterGlow.TOP, step));
        if (glow == step) return;
        int lightBefore = LetterGlow.light(glowStep());
        glow = step;
        if (level == null) return;
        LetterGlow.put(level, worldPosition, step);
        setChanged();
        if (!level.isClientSide) {
            boolean stillGlowing = getBlockState().getValue(LetterBlock.GLOWING) && step > 0;
            if (stillGlowing && LetterGlow.light(step) != lightBefore) level.getLightEngine().checkBlock(worldPosition);
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    // ---- Nameable: a custom character is the letter's name, so the dropped item keeps it ----

    @Override
    public Component getName() {
        return hasCustomCharacter() ? characterName() : getBlockState().getBlock().getName();
    }

    @Override
    public boolean hasCustomName() {
        return hasCustomCharacter();
    }

    @Nullable
    @Override
    public Component getCustomName() {
        return hasCustomCharacter() ? characterName() : null;
    }

    private Component characterName() {
        return Component.literal(new String(Character.toChars(character)));
    }

    // ---- client: the square, the light colour ----

    /** Client: which square this block is in and where. Recomputed for the whole region when stale. */
    public SquareCut.Tile tile() {
        if (tileDirty && level != null) {
            LetterGroups.retile(level, worldPosition);
            if (tileDirty) {
                // the region did not include this block (its state changed under it): stand alone
                tile = SquareCut.Tile.SINGLE;
                tileDirty = false;
            }
        }
        return tile;
    }

    void setTile(SquareCut.Tile tile) {
        boolean changed = !tile.equals(this.tile);
        this.tile = tile;
        this.tileDirty = false;
        if (changed && level != null && level.isClientSide) LetterMeshes.changed(this);
    }

    void markTileDirty() {
        tileDirty = true;
        if (level != null && level.isClientSide) LetterMeshes.changed(this);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null) LetterGlow.put(level, worldPosition, glow);
        if (level != null && level.isClientSide) {
            // a light engine that lit the chunk before this block entity loaded took the top step: relight a dimmer one
            int step = glowStep();
            if (step > 0 && step < LetterGlow.TOP) {
                level.getLightEngine().checkBlock(worldPosition);
                LetterLightColors.relight(this);
            }
            LetterGroups.invalidateAround(level, worldPosition, getBlockState());
            LetterLightColors.publish(this);
            LetterMeshes.add(this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null) LetterGlow.forget(level, worldPosition);
        if (level != null && level.isClientSide) {
            LetterGroups.invalidateAround(level, worldPosition, getBlockState());
            LetterLightColors.forget(this);
            LetterMeshes.remove(this);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Color", color.getName());
        if (character != 0) tag.putInt("Char", character);
        if (offsetX != 0) tag.putInt("OffsetX", offsetX);
        if (offsetY != 0) tag.putInt("OffsetY", offsetY);
        if (glow != 0) tag.putInt("Glow", glow);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        color = DyeColor.byName(tag.getString("Color"), DyeColor.WHITE);
        offsetX = tag.getInt("OffsetX");
        offsetY = tag.getInt("OffsetY");
        int before = character;
        int saved = tag.contains("Char") ? tag.getInt("Char") : 0;
        // Only a real code point is kept; anything else is the block's own letter. The tag can be written by hand (a
        // command, a creative player's item), and a number that is no character threw when the letter was named or
        // drawn: on the server when it was broken, and on every client that saw it.
        character = Character.isValidCodePoint(saved) ? saved : 0;
        int glowBefore = glow;
        int savedGlow = tag.getInt("Glow");
        glow = savedGlow >= 1 && savedGlow <= LetterGlow.TOP ? savedGlow : 0;
        // a letter that glowed before steps existed (or a hand-written step outside them) glows at the top
        BlockState state = getBlockState();
        if (glow == 0 && state.getBlock() instanceof LetterBlock && state.getValue(LetterBlock.GLOWING)) glow = LetterGlow.TOP;
        if (level != null) LetterGlow.put(level, worldPosition, glow);
        if (level != null && level.isClientSide) {
            if (glowBefore != glow && getBlockState().getValue(LetterBlock.GLOWING)) {
                // the server relights and sends the light; relit here too, so the letter brightens with its new look
                level.getLightEngine().checkBlock(worldPosition);
                LetterLightColors.relight(this);
            }
            LetterLightColors.publish(this);
            // another character joins another region
            if (before != character) LetterGroups.invalidateAround(level, worldPosition, getBlockState());
            LetterMeshes.changed(this);
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
