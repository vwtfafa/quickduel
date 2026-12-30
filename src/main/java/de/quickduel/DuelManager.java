package de.quickduel;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;
import org.bukkit.util.Vector;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;

final class DuelManager {
    static final class Duel {
        final Player a, b;
        final BossBar bar = BossBar.bossBar(Component.text("Duell"), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
        boolean fighting, over;
        Player winner;
        BukkitTask task;
        final Set<Projectile> projectiles = new HashSet<>();
        String kit;

        Duel(Player a, Player b) {
            this.a = a;
            this.b = b;
        }

        Player other(Player p) { return p.equals(a) ? b : a; }
    }

    private record Request(UUID from, String kit, long expires) {}

    private final QuickDuelPlugin plugin;
    private final Map<UUID, Duel> duels = new HashMap<>();
    private final Map<UUID, Request> rematches = new HashMap<>(); // letzter Gegner + Kit
    private final Map<UUID, Long> fallSafe = new HashMap<>(); // nach Duellende kurz ohne Fallschaden
    private final Map<UUID, Request> requests = new HashMap<>(); // Schlüssel: Herausgeforderter

    DuelManager(QuickDuelPlugin plugin) { this.plugin = plugin; }

    Duel duel(Player p) { return duels.get(p.getUniqueId()); }

    boolean isFallSafe(Player p) {
        return fallSafe.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    static void msg(Player p, String text, NamedTextColor color) {
        p.sendMessage(Component.text("[Duell] " + text, color));
    }

    void request(Player from, Player to, String kit) {
        if (from.equals(to)) { msg(from, "Du kannst dich nicht selbst herausfordern.", NamedTextColor.RED); return; }
        if (!acceptsRequests(to)) { msg(from, to.getName() + " nimmt gerade keine Anfragen an.", NamedTextColor.RED); return; }
        if (duel(from) != null || duel(to) != null) { msg(from, "Einer von euch ist schon im Duell.", NamedTextColor.RED); return; }
        Request old = requests.get(to.getUniqueId());
        if (old != null && old.expires() > System.currentTimeMillis()) {
            msg(from, to.getName() + " hat schon eine offene Anfrage.", NamedTextColor.RED);
            return;
        }
        long seconds = plugin.getConfig().getLong("anfrage-sekunden", 30);
        requests.put(to.getUniqueId(), new Request(from.getUniqueId(), kit, System.currentTimeMillis() + seconds * 1000));
        msg(from, "Anfrage an " + to.getName() + " gesendet (" + kit + ").", NamedTextColor.GREEN);
        msg(to, from.getName() + " fordert dich heraus! Kit: " + kit, NamedTextColor.GOLD);
        to.playSound(to.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        to.sendMessage(Component.text("[ANNEHMEN]", NamedTextColor.GREEN)
                .clickEvent(ClickEvent.runCommand("/quickduel accept"))
                .append(Component.text("   "))
                .append(Component.text("[ABLEHNEN]", NamedTextColor.RED)
                        .clickEvent(ClickEvent.runCommand("/quickduel deny"))));
    }

    private NamespacedKey toggleKey() { return new NamespacedKey(plugin, "keine-anfragen"); }

    boolean acceptsRequests(Player p) {
        return !p.getPersistentDataContainer().has(toggleKey());
    }

    void toggle(Player p) {
        if (acceptsRequests(p)) {
            p.getPersistentDataContainer().set(toggleKey(), PersistentDataType.BOOLEAN, true);
            requests.remove(p.getUniqueId());
            msg(p, "Duell-Anfragen sind jetzt aus.", NamedTextColor.RED);
        } else {
            p.getPersistentDataContainer().remove(toggleKey());
            msg(p, "Duell-Anfragen sind jetzt an.", NamedTextColor.GREEN);
        }
    }

    void rematch(Player p) {
        Request last = rematches.get(p.getUniqueId());
        Player opponent = last == null ? null : Bukkit.getPlayer(last.from());
        if (opponent == null || !p.canSee(opponent)) { msg(p, "Kein Gegner für eine Revanche online.", NamedTextColor.RED); return; }
        if (plugin.getConfig().getConfigurationSection("kits." + last.kit()) == null) { msg(p, "Das Kit gibt es nicht mehr.", NamedTextColor.RED); return; }
        Request open = requests.get(p.getUniqueId());
        if (open != null && open.from().equals(last.from()) && open.expires() > System.currentTimeMillis()) accept(p);
        else request(p, opponent, last.kit());
    }

    void deny(Player p) {
        Request r = requests.remove(p.getUniqueId());
        if (r == null) { msg(p, "Keine offene Anfrage.", NamedTextColor.RED); return; }
        Player from = Bukkit.getPlayer(r.from());
        if (from != null) msg(from, p.getName() + " hat abgelehnt.", NamedTextColor.RED);
        msg(p, "Abgelehnt.", NamedTextColor.GRAY);
    }

    void accept(Player p) {
        Request r = requests.remove(p.getUniqueId());
        if (r == null || r.expires() < System.currentTimeMillis()) { msg(p, "Keine gültige Anfrage.", NamedTextColor.RED); return; }
        Player from = Bukkit.getPlayer(r.from());
        if (from == null || from.isDead() || p.isDead() || duel(from) != null || duel(p) != null) {
            msg(p, "Das Duell kann gerade nicht starten.", NamedTextColor.RED);
            return;
        }
        ConfigurationSection kit = plugin.getConfig().getConfigurationSection("kits." + r.kit());
        if (kit == null) { msg(p, "Das Kit gibt es nicht mehr.", NamedTextColor.RED); return; }

        from.closeInventory();
        p.closeInventory();
        try {
            Snapshot.save(plugin, from);
            Snapshot.save(plugin, p);
        } catch (IOException e) {
            plugin.getLogger().severe(e.getMessage());
            // Noch wurde nichts verändert, evtl. angelegte Snapshots werden zurückgespielt
            Snapshot.restore(plugin, from);
            Snapshot.restore(plugin, p);
            msg(p, "Inventar konnte nicht gesichert werden.", NamedTextColor.RED);
            return;
        }

        Duel d = new Duel(from, p);
        d.kit = r.kit();
        duels.put(from.getUniqueId(), d);
        duels.put(p.getUniqueId(), d);
        prepare(from, kit);
        prepare(p, kit);
        start(d);
    }

    private void prepare(Player p, ConfigurationSection kit) {
        p.leaveVehicle();
        p.setGameMode(GameMode.SURVIVAL);
        p.setAllowFlight(false);
        p.clearActivePotionEffects();
        p.setHealth(p.getAttribute(Attribute.MAX_HEALTH).getValue());
        p.setFoodLevel(20);
        p.setSaturation(10);
        p.setFireTicks(0);
        PlayerInventory inv = p.getInventory();
        inv.clear();
        for (String entry : kit.getStringList("items")) inv.addItem(item(entry));
        List<String> armor = kit.getStringList("ruestung"); // Helm, Brust, Hose, Schuhe
        if (armor.size() == 4) {
            inv.setHelmet(item(armor.get(0)));
            inv.setChestplate(item(armor.get(1)));
            inv.setLeggings(item(armor.get(2)));
            inv.setBoots(item(armor.get(3)));
        }
        String off = kit.getString("offhand");
        if (off != null) inv.setItemInOffHand(item(off));
        inv.setHeldItemSlot(0);
    }

    /** Format: MATERIAL[:Anzahl] [verzauberung=stufe ...] [potion=typ] */
    private ItemStack item(String entry) {
        String[] tokens = entry.trim().split("\\s+");
        String[] head = tokens[0].split(":");
        Material m = Material.matchMaterial(head[0]);
        if (m == null) {
            plugin.getLogger().warning("Unbekanntes Item in config.yml: " + entry);
            return new ItemStack(Material.STICK);
        }
        int amount = 1;
        if (head.length > 1) {
            try {
                amount = Integer.parseInt(head[1]);
            } catch (NumberFormatException e) {
                plugin.getLogger().warning("Ungültige Anzahl in config.yml: " + entry);
            }
        }
        ItemStack stack = new ItemStack(m, amount);
        for (int i = 1; i < tokens.length; i++) apply(stack, tokens[i].toLowerCase(Locale.ROOT), entry);
        return stack;
    }

    private void apply(ItemStack stack, String token, String entry) {
        String[] kv = token.split("=");
        try {
            if (kv.length != 2) throw new IllegalArgumentException();
            if (kv[0].equals("potion")) {
                if (!(stack.getItemMeta() instanceof PotionMeta meta)) throw new IllegalArgumentException();
                meta.setBasePotionType(PotionType.valueOf(kv[1].toUpperCase(Locale.ROOT)));
                stack.setItemMeta(meta);
                return;
            }
            Enchantment enchantment = RegistryAccess.registryAccess()
                    .getRegistry(RegistryKey.ENCHANTMENT).get(NamespacedKey.minecraft(kv[0]));
            if (enchantment == null) throw new IllegalArgumentException();
            stack.addUnsafeEnchantment(enchantment, Integer.parseInt(kv[1]));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Ungültige Angabe '" + token + "' in config.yml: " + entry);
        }
    }

    private void start(Duel d) {
        int countdown = plugin.getConfig().getInt("countdown-sekunden", 5);
        int max = plugin.getConfig().getInt("max-duell-sekunden", 300);
        int[] time = {0};
        d.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (time[0] < countdown) {
                title(d, String.valueOf(countdown - time[0]));
            } else if (time[0] == countdown) {
                d.fighting = true;
                title(d, "KÄMPFT!");
                d.a.showBossBar(d.bar);
                d.b.showBossBar(d.bar);
            } else if (time[0] >= countdown + max) {
                end(d, null);
                return;
            }
            if (time[0] >= countdown) {
                int left = countdown + max - time[0];
                d.bar.name(Component.text(String.format("%s vs %s  |  %d:%02d",
                        d.a.getName(), d.b.getName(), left / 60, left % 60)));
                d.bar.progress(Math.max(0f, Math.min(1f, (float) left / max)));
            }
            time[0]++;
        }, 0L, 20L);
    }

    private void title(Duel d, String text) {
        for (Player p : List.of(d.a, d.b)) {
            p.showTitle(Title.title(Component.text(text, NamedTextColor.GOLD), Component.empty()));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f);
        }
    }

    /** Beendet das Duell im nächsten Tick (sicher aus Events heraus). */
    void finishLater(Duel d, Player winner) {
        if (d.over) return;
        d.over = true;
        d.winner = winner;
        Bukkit.getScheduler().runTask(plugin, () -> end(d, winner));
    }

    void end(Duel d, Player winner) {
        if (duels.remove(d.a.getUniqueId(), d) == false) return; // schon beendet
        duels.remove(d.b.getUniqueId());
        d.over = true;
        d.task.cancel();
        rematches.put(d.a.getUniqueId(), new Request(d.b.getUniqueId(), d.kit, 0));
        rematches.put(d.b.getUniqueId(), new Request(d.a.getUniqueId(), d.kit, 0));
        d.projectiles.forEach(Projectile::remove);
        for (Player p : List.of(d.a, d.b)) {
            p.hideBossBar(d.bar);
            if (!p.isDead()) {
                Snapshot.restore(plugin, p); // Tote: erst beim Respawn
                // Windladungen/Perlen: niemand soll mit echtem Inventar zu Tode stürzen
                p.setVelocity(new Vector());
                fallSafe.put(p.getUniqueId(), System.currentTimeMillis() + 10_000);
            }
            String result = winner == null ? "UNENTSCHIEDEN" : p.equals(winner) ? "SIEG!" : "NIEDERLAGE";
            p.showTitle(Title.title(
                    Component.text(result, p.equals(winner) ? NamedTextColor.GREEN : NamedTextColor.RED),
                    Component.text(winner == null ? "Zeit abgelaufen oder abgebrochen" : winner.getName() + " hat gewonnen")));
            msg(p, winner == null ? "Unentschieden / abgebrochen." : winner.getName() + " hat gewonnen!", NamedTextColor.GOLD);
            p.sendMessage(Component.text("[REVANCHE]", NamedTextColor.YELLOW)
                    .clickEvent(ClickEvent.runCommand("/quickduel rematch")));
        }
        if (winner != null) addStats(winner, d.other(winner));
    }

    void quit(Player p) {
        requests.remove(p.getUniqueId());
        requests.values().removeIf(r -> r.from().equals(p.getUniqueId()));
        Duel d = duel(p);
        if (d != null) end(d, d.over ? d.winner : d.other(p));
    }

    void shutdown() {
        new HashSet<>(duels.values()).forEach(d -> end(d, d.winner));
    }

    private void addStats(Player winner, Player loser) {
        File f = new File(plugin.getDataFolder(), "stats.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        String w = winner.getUniqueId() + ".siege", l = loser.getUniqueId() + ".niederlagen";
        y.set(w, y.getInt(w) + 1);
        y.set(l, y.getInt(l) + 1);
        try { y.save(f); } catch (IOException e) { plugin.getLogger().warning(e.getMessage()); }
    }

    void showTop(Player p) {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "stats.yml"));
        List<String> top = y.getKeys(false).stream()
                .filter(id -> y.getInt(id + ".siege") > 0)
                .sorted(Comparator.comparingInt((String id) -> y.getInt(id + ".siege")).reversed())
                .limit(10)
                .toList();
        if (top.isEmpty()) { msg(p, "Noch keine Siege.", NamedTextColor.GRAY); return; }
        msg(p, "Bestenliste:", NamedTextColor.GOLD);
        int place = 1;
        for (String id : top) {
            String name = Bukkit.getOfflinePlayer(UUID.fromString(id)).getName();
            msg(p, place++ + ". " + (name == null ? "Unbekannt" : name) + " – "
                    + y.getInt(id + ".siege") + " Siege", NamedTextColor.AQUA);
        }
    }

    void showStats(Player p) {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "stats.yml"));
        msg(p, "Siege: " + y.getInt(p.getUniqueId() + ".siege")
                + " | Niederlagen: " + y.getInt(p.getUniqueId() + ".niederlagen"), NamedTextColor.AQUA);
    }
}
