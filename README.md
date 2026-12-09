# Giant Letters

Letters, digits and symbols for your builds, on Forge 1.20.1: 94 blocks (A to Z, a to z, 0 to 9 and the 32 symbols of a keyboard), and any other character the font draws through an anvil. A letter is a one-pixel plate on a wall, a floor or a ceiling; the same letter in a square becomes one bigger letter. They are drawn with the game's own font, so they look like sign text and follow a font resource pack as sign text does.

**Requires:** Minecraft 1.20.1, Forge 47.4 or newer, on the server and every client. No other mod. **Optional:** Colorful Lighting (a glowing letter's light takes its dye's colour).

## Install

The jar in `mods` on both sides. The config is the world's `serverconfig/giantletters-server.toml` (synced to clients).

## Features

### Getting and placing letters
- Paper in a stonecutter gives every letter; any letter goes back in and becomes any other. Their own creative tab, Giant Letters.
- Rename a letter in an anvil to exactly one character (`é`, `ß`, `♥`, `→`, `日`, anything a sign can show) and it becomes that character, in the hand and on the wall; a glyph wider than the line is shrunk to its square.
- A letter is placed against the face you click: a wall (upright, facing you), a floor (its top away from you) or a ceiling (its top toward you). Nothing collides with it, it can be waterlogged, and it pops off when the block behind it goes.

### Bigger letters
Letters of one character that touch join, and the group is cut into squares: a 3x3 of `A` is one big A, a 9x9 a huge one, up to `letters.maxLetterSize` across (32). Two squares side by side stay two letters. A letter placed while sneaking never joins, like a sneak-placed chest.

### Colour and glow
Right-click with a dye and the whole letter takes the colour, one dye however big it is. Glow ink makes it glow one step brighter per ink, the fourth step the full glow of sign text (full bright, with the dark outline); each step gives more light, up to `letters.glowLightLevel` (7) at the top. Sneak and right-click with an ink sac to step the glow down; a plain ink sac makes the letter black and takes the glow away. Colour and glow are lost when the letter is broken, as a sign's are. With Colorful Lighting the light has the dye's colour.

### Spacing
Letters sit centred in their block, like a monospace font. Right-click a letter with an empty hand and it moves one pixel toward the side of the face you clicked (left, right, up, down, a corner for both; the middle does nothing); sneak and right-click to centre it again. A big letter moves as a whole, up to half its blocks each way, and may reach into its neighbour's block; its click zones are thirds of the whole letter (the middle-left block of a 3x3 shifts it left). The server takes one such click (a dye, an ink or a shift) from a player every two ticks, four at once, so holding the button never floods it; machines' players are not limited (`-Dgiantletters.clickLimit=false` takes every click).

### How they are drawn
The glyph comes from the live font the sign renderer uses and is drawn as quads on the font's texture, every letter at one scale on a common baseline, lit as smoothly as the wall it hangs on (with the game's light and Colorful Lighting's). A client draws its letters as static meshes per chunk section, rebuilt only when a letter in it changes, so a dozen big letters cost next to nothing. A letter on a Valkyrien Skies ship or in a preview is drawn by its block entity renderer under that mod's transform. Switches for a run: `-Dgiantletters.smoothLight=false`, `-Dgiantletters.batchedLetters=false`.

## Configuration

`serverconfig/giantletters-server.toml`:

| Key | Default | What it does |
| --- | --- | --- |
| `letters.glowLightLevel` | 7 | The light a letter gives at the top glow step, 0 to 15 (0: none, as a glowing sign). The steps below give a share of it (2, 4, 6, 7 at the default). |
| `letters.maxLetterSize` | 32 | The biggest square that becomes one letter, in blocks across (2 to 64). |

## Building

`./gradlew build` (Java 17, Forge 1.20.1); the jar lands in `build/libs`. `tools/generate_assets.py` writes the per-letter JSON (blockstates, item models, loot tables, stonecutter recipes, tags, lang) from the list in `Letters.java`: run it after changing that list. The square cut has unit tests (`SquareCut`). The version history is `CHANGELOG.md`; the design notes are `../GIANT_LETTERS_DESIGN.md`.

## Licence

GPL-3.0 (`LICENSE.txt`).
