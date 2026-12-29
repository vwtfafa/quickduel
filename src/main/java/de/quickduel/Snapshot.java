package de.quickduel;

import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Sichert den Spielerzustand auf die Festplatte, damit auch nach einem Crash nichts verloren geht. */
final class Snapshot {
    private Snapshot() {}

    private static File file(QuickDuelPlugin plugin, Player p) {
        return new File(plugin.getDataFolder(), "snapshots/" + p.getUniqueId() + ".yml");
    }

    static void save(QuickDuelPlugin plugin, Player p) throws IOException {
        File f = file(plugin, p);
        if (f.exists()) throw new IOException("Alter Snapshot noch vorhanden: " + f.getName());
        YamlConfiguration y = new YamlConfiguration();
        ItemStack[] items = p.getInventory().getContents();
        for (int i = 0; i < items.length; i++) y.set("items." + i, items[i]);
        y.set("gamemode", p.getGameMode().name());
        y.set("health", p.getHealth());
        y.set("food", p.getFoodLevel());
        y.set("saturation", p.getSaturation());
        y.set("level", p.getLevel());
        y.set("exp", p.getExp());
        y.set("allowFlight", p.getAllowFlight());
        y.set("effects", List.copyOf(p.getActivePotionEffects()));
        y.save(f);
    }

    static void restore(QuickDuelPlugin plugin, Player p) {
        File f = file(plugin, p);
        if (!f.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        if (!y.contains("gamemode")) {
            plugin.getLogger().severe("Snapshot unlesbar: " + f.getPath());
            return;
        }
        p.closeInventory();
        p.setItemOnCursor(null);
        ItemStack[] items = new ItemStack[p.getInventory().getContents().length];
        for (int i = 0; i < items.length; i++) items[i] = y.getItemStack("items." + i);
        p.getInventory().setContents(items);
        p.setGameMode(GameMode.valueOf(y.getString("gamemode")));
        p.setAllowFlight(y.getBoolean("allowFlight"));
        p.clearActivePotionEffects();
        for (Object o : y.getList("effects", List.of())) {
            if (o instanceof PotionEffect effect) p.addPotionEffect(effect);
        }
        double max = p.getAttribute(Attribute.MAX_HEALTH).getValue();
        p.setHealth(Math.max(1, Math.min(max, y.getDouble("health"))));
        p.setFoodLevel(y.getInt("food"));
        p.setSaturation((float) y.getDouble("saturation"));
        p.setLevel(y.getInt("level"));
        p.setExp((float) y.getDouble("exp"));
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.saveData();
        if (!f.delete()) plugin.getLogger().warning("Snapshot nicht gelöscht: " + f.getPath());
    }
}
