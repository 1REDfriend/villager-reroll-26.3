# Villager Trade Reroller for Minecraft 26.4 (Fabric)

A client-side Fabric mod that rerolls villager trades for you. It breaks and replaces the workstation, opens the trade screen, reads the offers, and stops as soon as it finds what you asked for: Mending, Unbreaking III, a cheap emerald trade, or whatever else is on your list.

This is a fork of [Villager Reroll by Joplayz](https://github.com/Joplayz/villager-reroll). Version 2.0.0 is built on Joplayz's 4.1.2 code, ported to Minecraft 26.4, with this fork's survival helpers added back on top.

## Features

From the original (4.1.2):

- Several book or item searches at once, each with a minimum level or quantity and a price limit. Any match stops the reroller.
- All 13 vanilla workstations, not only the lectern.
- A **Find trades** button inside the villager's trade screen, with the novice trades for that profession.
- Saved best offers per search, with **Search better**, **Keep this result**, ignore and reset.
- Named wishlists with clipboard import and export.
- Pause and resume without losing the attempt count or elapsed time, and a clear reason whenever it stops.
- A compact or detailed HUD you can drag, resize and snap.
- English and Russian translations.

Added by this fork:

- **Walks to pick up a dropped workstation.** If the broken block drops out of pickup range, it sneaks over, picks it up and walks back. It sidesteps a villager or post in the way and hops up one-block steps.
- **Finds the workstation anywhere in your inventory.** The hotbar, the offhand or the main inventory all work. A stack deeper in the inventory is swapped into the hotbar.
- **Outlines the villager being rerolled**, so you can see which one it picked. Only you see the outline.
- **`/reroll` chat commands** that run on your client only. They're useful when another mod takes over the pause-menu button that Mod Menu normally uses.
- A cleaner search list. Each search shows its icon, its limit, the best offer so far and a coloured status, and there are quick toggles for pickup and the outline.

## Requirements

| Mod | Version |
|-|-|
| Minecraft | 26.4 |
| [Fabric Loader](https://fabricmc.net/use/) | 0.20.1 or newer |
| [Fabric API](https://modrinth.com/mod/fabric-api) | 0.169.3+26.4 |
| [YetAnotherConfigLib (YACL)](https://modrinth.com/mod/yacl) | 3.9.12+26.4-fabric |
| [Mod Menu](https://modrinth.com/mod/modmenu) | 22.0.0-rc.1 |

It's a client-only mod. The server doesn't need it installed.

## Quick start

1. Carry some workstations (lecterns for books) and an axe.
2. Look at an unemployed or novice villager and press **L**. Pick its workstation spot and confirm.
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
| `/reroll villager` / `villager clear` | Select the villager you're looking at, or clear the selection |
| `/reroll add <enchant> [minLevel] [maxCost]` | Add or update a book search |
| `/reroll remove <enchant>` / `list` / `clear` | Manage the search list |
| `/reroll hud on\|off` | Show or hide the HUD |
| `/reroll hud details true\|false` | Switch between the compact and detailed HUD |
| `/reroll hud move` | Open the screen to drag and resize the HUD |
| `/reroll delay close\|retry <ticks>` | Timing between steps |
| `/reroll pickup true\|false` | Walk to a dropped workstation and back |
| `/reroll highlight true\|false` | Outline the villager being rerolled |
| `/reroll settings` | Show the current settings |
| `/reroll config` / `config more` | Open the search list or the settings screen |
| `/reroll debug` | Show what the mod sees in your hotbar, offhand and inventory |

## Keys

| Key | Action |
|-|-|
| J | Start / pause |
| K | Emergency stop |
| L | Select the villager or workstation you're looking at |
| N | Search list |
| H | Next HUD page (detailed HUD) |

All keys can be rebound under Controls. Settings live in `config/villager-reroll.json`.

## Things to know

- Only novice trades that nobody has traded for can be rerolled. Once you trade, the offers are locked.
- The pickup walk heads straight for the item. It sidesteps when blocked and hops one-block steps, but it doesn't path around walls. If it can't get there in 10 seconds, it pauses and tells you why.
- The mod turns your character while walking. Some anti-cheat plugins don't like that. Turn it off with `/reroll pickup false` if your server complains.
- The trade suggestions use vanilla novice trades. A modded server or a datapack can change them, and custom searches still work there.
- Check your server's rules before using any automation mod.

## Building from source

You need JDK 25.

```powershell
.\gradlew.bat build
```

The jar ends up in `build/libs/`. `.\gradlew.bat runClientGameTest` runs the in-game tests. They open a Minecraft window and move the mouse, so leave it alone while they run.

## Credits

The original mod, the reroll state machine, the search, wishlist and HUD systems, and the Russian translation are by [Joplayz](https://github.com/Joplayz) ([villager-reroll](https://github.com/Joplayz/villager-reroll)). This fork adds the 26.4 port, the pickup walk, inventory placement, the villager outline, the `/reroll` commands and the reworked search list.

## Support

If this mod saved you a few hundred lecterns, you can [buy me a coffee](https://buymeacoffee.com/tongtongkok).

<a href="https://buymeacoffee.com/tongtongkok"><img width="200" height="200" alt="Buy Me a Coffee QR code" src="https://github.com/user-attachments/assets/4034910a-9019-498d-a3e7-85d96b789e5e" /></a>

## License

MIT, same as the original. See [LICENSE](LICENSE). The original copyright notice is kept.
