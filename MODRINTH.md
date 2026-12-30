# Modrinth-Formular

- **Name:** QuickDuel
- **Summary:** 1v1 duels with 8 PvP kits. Your inventory is saved and restored automatically.
- **Project type:** Plugin · **Loaders:** Paper, Purpur · **Environment:** Server
- **Game version:** 26.4 · **Java:** 25
- **Categories:** Game Mechanics, Minigame
- **License:** MIT
- **Version:** 1.2.0 (Changelog: CHANGELOG.md) · **Icon:** icon.png

## Description (ab hier kopieren)

**QuickDuel** adds quick 1v1 duels to your Paper server. No setup needed.

`/qd` opens a player menu; pick an opponent and a kit, the opponent clicks accept, fight!

### Kits
Sword · Axe · Bow · Mace PvP · NethPot · DiaPot · SMP · Netherite OP

Inspired by popular practice PvP kits. Everything is editable in `config.yml`.

### Features
- Inventory, XP, health and effects are saved to disk and restored after the duel
- Nobody really dies and nothing drops
- Outsiders cannot interfere
- Stats and leaderboard

### Commands
| Command | Description |
|---|---|
| `/qd` | Player menu |
| `/qd toggle` / `rematch` | Block requests / rematch |
| `/qd <player> [kit]` | Challenge a player |
| `/qd accept` / `deny` | Answer a request |
| `/qd leave` | Give up |
| `/qd stats` / `top` | Your stats / leaderboard |
| `/qd reload` | Reload config (`quickduel.admin`) |

Note: duels take place where the players are standing (no arena system). In-game messages are German.
