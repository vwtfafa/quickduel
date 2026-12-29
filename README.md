# QuickDuel

**Kurzbeschreibung (Modriff):**  
QuickDuel ist ein Bukkit/Paper Plugin für Minecraft, das Spielern ermöglicht, duellieren zu können mit individuellen Kits (z. B. Schwert, Bogen, Axt). Spieler fordern sich über den Befehl `/quickduel <Spieler> [Kit]`, akzeptieren oder ablehnen das Duell, und kämpfen mit vordefinierten Rüstungen und Items. Das Plugin verwaltet Duellzustände, Statistiken (Siege/Niederlagen) und sorgt für faire Spielerinteraktionen.

## Features

- **Kits**: Schwert, Bogen, Axt (benutzerdefinierbare Items & Rüstung)
- **Befehl**: `/quickduel <Spieler> [Kit]` (oder Aliase `qd`, `quckduel`)
- **Duellmodus**: 5‑Sekunden‑Countdown → 5 Minuten Kampf → Ergebnis (Sieg/Niederlage/Unentschieden)
- **Statistiken**: Siege und Niederlagen werden in `stats.yml` gespeichert
- **Konfiguration**: Anpassbare Sekunden für Anfrage, Countdown, Duelldauer

## Build & Run

1. **Java‑Toolchain**: JDK 25 (oder höher) via Gradle‑Toolchain
2. **Bauen**: `./gradlew build`
3. **Plugin laden**: In ein Paper‑/Bukkit‑Server‑Verzeichnis kopieren (z. B. `plugins/QuickDuel.jar`)
4. **Starten**: Server starten, Plugin automatisch aktivieren

## Lizenz

MIT – frei nutzbar, modifizierbar und weiterverbreitbar.

---

## CI/CD Workflow

Dieses Projekt nutzt GitHub Actions, um bei jedem Commit zu **main** automatisch:

1. **Build**: Gradle‑Build (JDK 25) → JAR‑Datei erzeugen
2. **Release**: Automatischer GitHub‑Release mit der JAR‑Datei (Version aus `build.gradle.kts`)

Der Release‑Tag lautet `v<Version>`, z. B. `v1.0.0`. Der Release‑Titel ist `QuickDuel v<Version>`.