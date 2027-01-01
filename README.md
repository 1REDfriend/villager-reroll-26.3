# Villager Trade Reroller for Minecraft 26.4 and 26.4.1 (Fabric)

A client-side Fabric mod that rerolls villager trades for you. It breaks and replaces the workstation, opens the trade screen, reads the offers, and stops as soon as it finds what you asked for: Mending, Unbreaking III, a cheap emerald trade, or whatever else is on your list.

This is a fork of [Villager Reroll by Joplayz](https://github.com/Joplayz/villager-reroll). Version 2 is built on Joplayz's 4.1.2 code, ported to Minecraft 26.4, with this fork's survival helpers added back on top.

## Features

From the original (4.1.2):

- Several book or item searches at once, each with a price limit. A book search locks one exact tier, or accepts any tier. An item search has a minimum quantity. Any match stops the reroller.
- All 13 vanilla workstations, not only the lectern.
- A **Find trades** button inside the villager's trade screen, with the novice trades for that profession.
- Saved best offers per search, with **Search better**, **Keep this result**, ignore and reset.
- Named wishlists with clipboard import and export.
- Pause and resume without losing the attempt count or elapsed time, and a clear reason whenever it stops.
- A compact or detailed HUD you can drag, resize and snap.
- English and Russian translations.

Added by this fork:

- **Walks to pick up a dropped workstation.** If the broken block drops out of pickup range, it walks straight to it, picks it up and walks back to where you started.
- **Finds the workstation anywhere in your inventory.** The hotbar, the offhand or the main inventory all work. A stack deeper in the inventory is swapped into the hotbar.
- **Opens by itself near a villager.** Walk within 4 blocks of a villager with a job and a small panel and an outline appear. Walk more than 5 blocks away and they close. Both distances can be changed, and only you see the outline.
- **Works in a crowded trading hall.** It follows the villager you look at, or the nearest one when you look at nobody. Lock one villager to keep it. Starting on a villager uses that villager's own workstation and leaves the neighbours alone.
- **Shortcuts with several keys.** Bind an action to one key or up to four together, such as Ctrl + V + F3.
- **Looks after your tools.** It stops when a tool is down to a share of its durability that you choose (5% by default), or uses it until it breaks. Lock one tool, several or none. Only locked tools are used, from anywhere in your inventory.
- **`/reroll` chat commands** that run on your client only. They're useful when another mod takes over the pause-menu button that Mod Menu normally uses.
- Screens redesigned to be easier to read, and one settings screen with every option, opened from Mod Menu.

## Requirements

| Mod | Version |
|-|-|
| Minecraft | 26.4 or 26.4.1 |
| [Fabric Loader](https://fabricmc.net/use/) | 0.20.1 or newer |
| [Fabric API](https://modrinth.com/mod/fabric-api) | 0.170.1+26.4.1 (runs on both) |
| [YetAnotherConfigLib (YACL)](https://modrinth.com/mod/yacl) | 3.9.12+26.4-fabric |
| [Mod Menu](https://modrinth.com/mod/modmenu) | 22.0.0-rc.3 |

It's a client-only mod. The server doesn't need it installed.

## Quick start

1. Carry some workstations (lecterns for books) and an axe.
2. Place a workstation next to a novice villager and walk up to it. The panel opens and the villager is outlined.
3. Press **N** and add what you want, or open the villager's trade screen and click **Find trades**.
4. Press **J** to start or pause. **K** is the emergency stop.

When it finds a match, it stops, plays a sound and keeps the trade screen open so you can lock the trade. Press **N** to keep the result, search for a better price, or move on to the next villager.

## Commands

Every command is client-side. Tab completion works for enchantment names.

| Command | What it does |
|-|-|
| `/reroll start` / `stop` / `new` | Resume, pause, or start a fresh session |
| `/reroll pos` | Set the workstation spot from the block you're looking at |
| `/reroll pos <x> <y> <z>` / `pos clear` | Set the spot by coordinates, or clear it |
| `/reroll villager` / `villager clear` | Lock the villager you're looking at, or unlock it |
| `/reroll add <enchant> [tier] [maxCost]` | Add or update a book search. The tier must match exactly. `0` accepts any tier, and leaving it out picks the highest |
| `/reroll remove <enchant>` / `list` / `clear` | Manage the search list |
| `/reroll hud on\|off` | Show or hide the HUD |
| `/reroll hud details true\|false` | Switch between the compact and detailed HUD |
| `/reroll hud move` | Open the screen to drag and resize the HUD |
| `/reroll delay close\|retry <ticks>` | Timing between steps |
| `/reroll pickup true\|false` | Let the mod walk: to a dropped workstation and back, and out of the workstation's spot. When off, it never moves you |
| `/reroll highlight true\|false` | Outline the villager being rerolled |
| `/reroll tools` | Choose which axes and pickaxes may be used |
| `/reroll durability <percent>` / `durability off` | Stop at this much durability (1 to 50), or use tools until they break |
| `/reroll settings` | Show the current settings |
| `/reroll config` / `config more` | Open the search list or the settings screen |
| `/reroll debug` | Show what the mod sees in your hotbar, offhand and inventory |

## Keys

| Key | Action |
|-|-|
| J | Start / pause |
| K | Emergency stop |
| Left Alt + V | Lock or unlock the villager you're looking at, or pick a workstation |
| N | Search list |
| H | Next panel page (detailed panel) |

Change them in the mod's settings under **Shortcuts**, not in Minecraft's Controls screen. Click a shortcut, hold up to four keys and let go. The screen warns you when a single key is already used by Minecraft or another mod. Keys you had changed in Controls are carried over once. Settings live in `config/villager-reroll.json`.

## Things to know

- Only novice trades that nobody has traded for can be rerolled. Once you trade, the offers are locked.
- The pickup walk is a straight line at normal walking speed. It doesn't jump, sidestep or path around walls. If it can't reach the item, or can't get back, within 20 seconds, it pauses and tells you why.
- The mod turns your character while walking. Some anti-cheat plugins don't like that. Turn it off with `/reroll pickup false` if your server complains. The mod then pauses and asks you to move instead.
- If you carry axes and all of them are at the durability limit, it stops. It only breaks the workstation by hand when you carry no suitable tool and the block still drops.
- A locked tool is recognised by its type, name and enchantments. Lock it again after you rename or enchant it.
- The trade suggestions use vanilla novice trades. A modded server or a datapack can change them, and custom searches still work there.
- Check your server's rules before using any automation mod.

## Building from source

You need JDK 25.

```powershell
.\gradlew.bat build
```

The jar ends up in `build/libs/`. `.\gradlew.bat runClientGameTest` runs the in-game tests, including a real trading hall. The test window stays off screen. Set `VILLAGER_REROLL_SHOW_TESTS=1` to watch it.

## Credits

The original mod, the reroll state machine, the search, wishlist and HUD systems, and the Russian translation are by [Joplayz](https://github.com/Joplayz) ([villager-reroll](https://github.com/Joplayz/villager-reroll)). This fork adds the 26.4 port, the pickup walk, inventory placement, the villager outline, the `/reroll` commands and the reworked search list.

## Support

If this mod saved you a few hundred lecterns, you can [buy me a coffee](https://buymeacoffee.com/tongtongkok).

<a href="https://buymeacoffee.com/tongtongkok"><img width="200" height="200" alt="Buy Me a Coffee QR code" src="https://github.com/user-attachments/assets/4034910a-9019-498d-a3e7-85d96b789e5e" /></a>

## License

MIT, same as the original. See [LICENSE](LICENSE). The original copyright notice is kept.
