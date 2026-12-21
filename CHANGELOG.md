# Changelog

## 0.1.9 (2026-12-12)

- A letter shifted along its face has no seam of light where its pieces cross a block edge. A shifted letter's pieces
  reach into the next blocks, and each piece kept the light of its own block, held at its edge where it went past it, so
  the light jumped where one block's piece ended and the next began (sharpest under Colorful Lighting's coloured light).
  Each piece is now cut at the block edges it crosses and every part is lit by the block it lies over.
- The light at a block corner of a letter is the mean of the blocks round that corner that hold light, whichever letter
  block asks for it. A block used to count its own light in place of a solid or unlit neighbour, so two letter blocks
  next to a solid block disagreed at their shared edge.

## 0.1.8 (2026-11-27)

- Letters are lit as smoothly as the wall they hang on. Each block of a letter gave its whole piece of the glyph one
  light, so a big letter in light that fades along a wall (a lamp to one side, a dyed portal's glow with Colorful
  Lighting) showed a step at every block edge. Now the light at each corner of a block's face is the mean of the four
  blocks round that corner, as the game's smooth lighting works it out for the wall, and the glyph takes it by where it
  lies on the face, with the game's own lighting and with Colorful Lighting's coloured light alike. Glowing letters
  stay full bright. With Smooth Lighting off in the video settings letters are lit one light per block as before, and
  `-Dgiantletters.smoothLight=false` keeps them that way.
- On a letter of several blocks, the empty-hand click zones that shift it span the whole letter's face. Each block of a
  big letter had nine tiny zones of its own, repeated on every block, so it was hard to tell where to click. Now the
  click is placed on the whole letter and its thirds are the zones: on a 3x3 letter the middle-left block shifts it
  left wherever it is clicked, the top-right block up and right, the middle block does nothing; a 2x2 letter is split
  in thirds of its own size the same way. Sneaking puts the letter back in the centre and the whole letter still moves
  as one; a one-block letter's zones are as before, and dyes and inks are unchanged.
- The smooth light and the letters' frames are worked out without making new objects each time, so a letter costs no
  more to draw than before.

## 0.1.7 (2026-11-16)

- Glow ink brightens a letter in steps: each ink makes it glow one step brighter, from a dim first step to the full
  glow of sign text at the fourth (full bright, with the dark outline), and a letter at the top takes no more ink.
  Each step gives more light, up to `letters.glowLightLevel` at the top (2, 4, 6 and 7 at the default). With Colorful
  Lighting the light keeps the letter's colour at every step.
- The steps below the top draw the letter at 40, 60 and 80 percent of its full glow, as bright on a dark night as in a
  lit room. Where the world already lights a letter more brightly (by day, beside a lamp) it is drawn by the world's
  light, so a glowing letter is never darker than an unglowing one.
- Sneaking with an ink sac steps a letter's glow down one and keeps its colour; a plain ink sac still makes it black and
  takes the glow away, as on a sign.
- The step is kept in the letter's block entity, so the blocks have no more states than before. A letter that glowed in
  an earlier version glows at the top step.

## 0.1.6 (2026-11-11)

- A click that dyes, inks or shifts a letter looks its whole letter up, a walk over every joined plate of the same
  character (up to 4096). The server took such clicks as fast as a client sent them; from one player it now takes one
  every two ticks, four at once (holding the button clicks every four ticks), and a click over that does nothing.
  Machines' players are not limited.
- That walk stops where the loaded world ends: on the server it read blocks in chunks that weren't loaded, which loaded
  them on the spot.
- A letter whose saved character is not a real code point (a block entity tag written by hand, with a command or by a
  creative player's item) shows its block's own letter. It threw when the letter was broken or drawn, on the server and
  on every client that saw it.

## 0.1.4 (2026-10-27)

- Floor and ceiling letters read the way the placer was looking: the block stores that direction (as a button does),
  and 0.1.3 read it as the direction toward the placer, so every floor and ceiling letter came out turned 180 degrees.
  Letters already placed keep their block state and now read the right way.
- The Giant Letters creative tab sits among the other mods' tabs after vanilla's, not on the first page.

## 0.1.3 (2026-10-26)

- Letters can be shifted along their face to fix spacing: right-click a letter with an empty hand and it moves one
  pixel toward the side of the face you clicked (left, right, up, down, or a corner for both; the middle does
  nothing); sneak and right-click to put it back in the centre. A big letter moves as a whole by its own pixels, up to
  half of its blocks each way, so a letter can be slid into its neighbour's space (kerning).

## 0.1.2 (2026-10-26)

- A creative tab of its own, Giant Letters, after Functional Blocks: A to Z, a to z, 0 to 9, the symbols. The
  letters no longer sit in Functional Blocks (the search tab still finds them).

## 0.1.1 (2026-10-26)

- The 32 printable ASCII symbols as letters too (`! " # $ % & ' ( ) * + , - . / : ; < = > ? @ [ \ ] ^ _ \` { | } ~`),
  cut on the stonecutter like the rest: 94 letters.
- Any other character the font draws: rename a letter in an anvil to exactly that one character (`é`, `ñ`, `ß`,
  `♥`, `→`, `日`...) and it shows it, in the hand and on the wall. Such letters join only letters of the same
  character, keep the character as their name when broken, and a character wider or taller than the line box is
  shrunk to fit its square.
- A glowing letter's light has its dye's colour under Colorful Lighting (its block light colour API, by reflection;
  white letters keep plain light).

## 0.1.0 (2026-10-26)

- 62 letter blocks: the capitals A to Z, the small letters a to z and the digits 0 to 9, for walls, floors and
  ceilings. A letter is a one-pixel plate against the face it hangs on, nothing collides with it, and it pops as an
  item when its wall goes.
- Drawn with the game's own font the way sign text is: a font resource pack or the Force Unicode Font option
  changes the letters too. Letters share one baseline and one scale, each centred in its square by its own width.
- A square of the same letter is one bigger letter (3x3, 9x9, up to `maxLetterSize`, 32). Two squares side by
  side stay two letters. A letter placed while sneaking never joins.
- Dye colours a whole letter (white until dyed), glow ink makes it glow with a sign's outline, an ink sac makes it
  black and takes the glow away. A glowing letter gives light (`glowLightLevel`, 7; 0 for none, as signs).
- Cut on the stonecutter from paper, or from any other letter.
