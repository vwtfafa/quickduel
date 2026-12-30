# QuickDuel

**Short description (mod):**  
QuickDuel is a Bukkit/Paper Minecraft plugin that lets players duel with customizable kits (Sword, Axe, Bow, Mace PvP, NethPot, DiaPot, SMP, Netherite OP). Players challenge each other via `/quickduel <player> [kit]`, accept or deny the duel, and fight with predefined armor and items. The plugin manages duel states, statistics (wins/losses), and ensures fair player interactions.

## Features

- **Kits**: Sword, Axe, Bow, Mace PvP, NethPot, DiaPot, SMP, Netherite OP (items, armor, enchantments and potions are configurable)
- **Leaderboard**: `/qd top`
- **Command**: `/quickduel <player> [kit]` (or aliases `qd`, `quckduel`)
- **Duel mode**: 5-second countdown → 5-minute fight → result (win/loss/draw)
- **Statistics**: Wins and losses stored in `stats.yml`
- **Configuration**: Adjustable seconds for request, countdown, and duel duration

## Build & Run

1. **Java toolchain**: JDK 25 (or higher) via Gradle toolchain
2. **Build**: `./gradlew build`
3. **Load plugin**: Copy to a Paper-/Bukkit-server directory (e.g., `plugins/QuickDuel.jar`)
4. **Start**: Start the server, plugin activates automatically

## Metrics

This plugin uses bStats (plugin ID `36381`) to collect anonymous usage statistics. You can opt out in `plugins/bStats/config.yml`.

## License

MIT - free to use, modify, and redistribute.

---

## CI/CD workflow

This project uses GitHub Actions to automatically run on every push to `main`:

1. **Build**: Gradle build (JDK 25) → generates JAR file
2. **Release**: Automatic GitHub Release with the JAR file (version from `build.gradle.kts`)

The release tag is `v<Version>`, e.g. `v1.0.0`. The release title is `QuickDuel v<Version>`.