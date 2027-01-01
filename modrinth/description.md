Automatically rerolls villager trades until one matches what you asked for: Mending, Unbreaking III, a cheap emerald trade, or anything else on your list. Client-side only, so the server doesn't need to install anything.

This is a Minecraft 26.4 fork of [Villager Reroller by joplayx](https://modrinth.com/mod/villager-reroller), built on the original's 4.1.2 code. The reroll loop, searches, wishlists and HUD are theirs. This version adds the 26.4 port and several survival helpers. If you're on 26.3 or older, use the original.

## How it works

You stand next to an unemployed or novice villager with a few workstations and a tool to break them. The mod places the workstation, waits for the villager to take the job, opens the trade screen and reads the offers. No match? It closes the screen, breaks the workstation and tries again. When an offer matches, it stops, plays a sound and leaves the trade screen open so you can lock the trade.

You can search for several books or items at once. A book search locks one exact tier or accepts any tier, and every search has its own price limit.

## Features

- **All 13 vanilla workstations**, not only the lectern.
- **Find trades** button inside the villager's trade screen, listing the novice trades for that profession.
- **Saved best offers**, so you can keep a result or carry on looking for a better price.
- **Named wishlists** with clipboard import and export.
- **Pause and resume** without losing the attempt count, and a clear reason whenever it stops.
- **HUD you can drag and resize** from 50% to 150%, compact or detailed.

## What this fork adds

- **Minecraft 26.4 and 26.4.1** support.
- **Workstations anywhere in your inventory.** Hotbar, offhand or main inventory all work.
- **Walks to pick up the workstation.** If the broken block lands out of reach, the mod walks over, picks it up and walks back to where you started.
- **Opens by itself near a villager.** A small panel and an outline appear within 4 blocks of a villager with a job and close after 5. You can change both distances.
- **Made for crowded trading halls.** It follows the villager you look at, you can lock one, and it leaves the neighbours' workstations alone.
- **Shortcuts with several keys**, such as Ctrl + V + F3.
- **Looks after your tools.** Stop at a durability percentage you choose, or use tools until they break. Lock one tool, several or none.
- **`/reroll` commands** for searches, the workstation spot, the HUD and timings. They run on your client and are never sent to the server. Useful when another mod hides the Mod Menu button.

## Quick start

1. Carry some workstations (lecterns for books) and an axe, and stand next to an unemployed or novice villager.
2. Look at the spot for the workstation and type `/reroll pos`.
3. Add a search: `/reroll add mending 1 20` (Mending, 20 emeralds at most), or press **N** for the search list.
4. Press **J** to start or pause. **K** is the emergency stop.

Type `/reroll` in chat to see the commands. `/reroll settings` shows your current values.

## Good to know

- Only novice trades that nobody has traded for can be rerolled.
- The pickup walk goes in a straight line. It won't jump or go around blocks, and it pauses after 20 seconds if something is in the way.
- The walk turns your character. If a server's anti-cheat complains, `/reroll pickup false` stops the mod from moving you at all.
- Check your server's rules before using automation mods.

## Requirements

Minecraft 26.4 or 26.4.1, Fabric Loader 0.20.1+, Fabric API, YetAnotherConfigLib and Mod Menu.

## Links

Source code and the full command list: [GitHub](https://github.com/1REDfriend/villager-reroll-26.3). Bug reports go to [GitHub Issues](https://github.com/1REDfriend/villager-reroll-26.3/issues).
