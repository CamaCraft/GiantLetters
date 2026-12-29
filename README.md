# Giant Letters

A Forge mod for Minecraft 1.20.1 that adds letters, digits and symbols for writing large text on your builds. They are drawn in the game's font, so a resource pack that changes the font changes the letters too.

## Features

- 94 letters: A to Z, a to z, 0 to 9 and the symbols on a keyboard. They have their own creative tab.
- Cut letters from paper in a stonecutter. Any letter can be cut into any other.
- For any other character, rename a letter in an anvil to that character, such as é, ß, ♥ or 日.
- Letters go on walls, floors and ceilings. You can walk through them.
- A square of the same letter becomes one bigger letter. A 3x3 square of A is one big A. Sneak while placing a letter to keep it single.
- One dye colors a whole letter. Glow ink makes it glow, one step brighter per ink sac up to four steps, and a glowing letter gives light.
- An ink sac turns a letter black and removes the glow. Sneak with an ink sac to take one step of glow away.
- Right-click a letter with an empty hand to move it one pixel toward the side you clicked. Sneak and right-click to center it.
- With Colorful Lighting, a glowing letter gives light in its color.

## Installation

Giant Letters needs Forge 47.4 or later. Put the jar in the `mods` folder of the server and of every client.

## Configuration

The settings are in `serverconfig/giantletters-server.toml` in the world's folder.

| Option | Default | What it does |
|---|---|---|
| `letters.glowLightLevel` | 7 | How much light a fully glowing letter gives. 0 for none. |
| `letters.maxLetterSize` | 32 | The biggest letter, in blocks across. |

## Building

You need Java 17. Run `./gradlew build`. The jar is in `build/libs`.

`tools/generate_assets.py` writes the models, recipes, loot tables and names of every letter. Run it after changing the list in `Letters.java`.

## License

GPL-3.0, see [LICENSE.txt](LICENSE.txt).
