package de.quickduel;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.stream.Stream;

public final class QuickDuelPlugin extends JavaPlugin implements Listener {
    private DuelManager duels;

    /** Kit-Auswahlmenü */
    private static final class Menu implements InventoryHolder {
        final UUID target;
        final Map<Integer, String> kits = new HashMap<>();
        Inventory inventory;
        Menu(UUID target) { this.target = target; }
        @Override public Inventory getInventory() { return inventory; }
    }

    /** Spielerauswahl */
    private static final class PlayerMenu implements InventoryHolder {
        final Map<Integer, UUID> players = new HashMap<>();
        int page;
        Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        addNewKits();
        duels = new DuelManager(this);
        getServer().getPluginManager().registerEvents(new DuelListener(this, duels), this);
        getServer().getPluginManager().registerEvents(this, this);

        int pluginId = 36381;
        Metrics metrics = new Metrics(this, pluginId);
        metrics.addCustomChart(new SimplePie("kit_count",
                () -> String.valueOf(kits().size())));
    }

    @Override
    public void onDisable() {
        if (duels != null) duels.shutdown();
    }

    /** Ergänzt nach einem Update einmalig neue Standard-Kits, vorhandene Kits bleiben unverändert. */
    private void addNewKits() {
        if (getConfig().isSet("config-version") || getConfig().getDefaults() == null) return;
        ConfigurationSection defaults = getConfig().getDefaults().getConfigurationSection("kits");
        if (defaults == null) return;
        for (String kit : defaults.getKeys(false)) {
            if (getConfig().isSet("kits." + kit)) continue;
            defaults.getConfigurationSection(kit).getValues(false)
                    .forEach((key, value) -> getConfig().set("kits." + kit + "." + key, value));
        }
        getConfig().set("config-version", 2);
        saveConfig();
    }

    private Set<String> kits() {
        ConfigurationSection s = getConfig().getConfigurationSection("kits");
        return s == null ? Set.of() : s.getKeys(false);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Nur für Spieler.");
            return true;
        }
        if (args.length == 0) {
            openPlayers(p, 0);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "accept" -> duels.accept(p);
            case "deny" -> duels.deny(p);
            case "stats" -> duels.showStats(p);
            case "top" -> duels.showTop(p);
            case "toggle" -> duels.toggle(p);
            case "rematch" -> duels.rematch(p);
            case "leave" -> {
                DuelManager.Duel d = duels.duel(p);
                if (d != null) duels.end(d, d.other(p));
            }
            case "reload" -> {
                if (p.hasPermission("quickduel.admin")) {
                    reloadConfig();
                    DuelManager.msg(p, "Config neu geladen.", NamedTextColor.GREEN);
                }
            }
            default -> {
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null || !p.canSee(target)) {
                    DuelManager.msg(p, "Spieler nicht online.", NamedTextColor.RED);
                } else if (args.length < 2) {
                    openMenu(p, target);
                } else if (!kits().contains(args[1].toLowerCase())) {
                    DuelManager.msg(p, "Kits: " + String.join(", ", kits()), NamedTextColor.RED);
                } else {
                    duels.request(p, target, args[1].toLowerCase());
                }
            }
        }
        return true;
    }

    private void openPlayers(Player p, int page) {
        if (duels.duel(p) != null) return;
        List<Player> others = Bukkit.getOnlinePlayers().stream()
                .filter(o -> !o.equals(p) && p.canSee(o))
                .map(o -> (Player) o)
                .sorted(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        int pages = Math.max(1, (others.size() + 44) / 45);
        PlayerMenu menu = new PlayerMenu();
        menu.page = Math.max(0, Math.min(page, pages - 1));
        menu.inventory = Bukkit.createInventory(menu, 54,
                Component.text("Duell – Spieler " + (menu.page + 1) + "/" + pages));
        int start = menu.page * 45;
        for (int slot = 0; slot < 45 && start + slot < others.size(); slot++) {
            Player other = others.get(start + slot);
            String status = duels.duel(other) != null ? "Im Duell"
                    : !duels.acceptsRequests(other) ? "Anfragen aus" : "Klicken zum Herausfordern";
            ItemStack head = button(Material.PLAYER_HEAD, other.getName(), status);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(other);
            head.setItemMeta(meta);
            menu.players.put(slot, other.getUniqueId());
            menu.inventory.setItem(slot, head);
        }
        if (others.isEmpty()) menu.inventory.setItem(22, button(Material.BARRIER, "Niemand sonst online", ""));
        if (menu.page > 0) menu.inventory.setItem(45, button(Material.ARROW, "Zurück", ""));
        menu.inventory.setItem(47, button(Material.BOOK, "Meine Statistik", ""));
        menu.inventory.setItem(48, button(Material.GOLD_INGOT, "Bestenliste", ""));
        menu.inventory.setItem(49, button(Material.CLOCK, "Aktualisieren", ""));
        menu.inventory.setItem(50, button(Material.DIAMOND_SWORD, "Revanche", "Gegen den letzten Gegner"));
        boolean on = duels.acceptsRequests(p);
        menu.inventory.setItem(51, button(on ? Material.LIME_DYE : Material.GRAY_DYE,
                on ? "Anfragen: AN" : "Anfragen: AUS", "Klicken zum Umschalten"));
        if (menu.page < pages - 1) menu.inventory.setItem(53, button(Material.ARROW, "Weiter", ""));
        p.openInventory(menu.inventory);
    }

    private ItemStack button(Material material, String name, String info) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text(name, NamedTextColor.GOLD));
        if (!info.isEmpty()) meta.lore(List.of(Component.text(info, NamedTextColor.GRAY)));
        stack.setItemMeta(meta);
        return stack;
    }

    private void clickPlayers(Player p, PlayerMenu menu, int slot) {
        UUID id = menu.players.get(slot);
        if (id != null) {
            Player target = Bukkit.getPlayer(id);
            if (target == null || duels.duel(target) != null || !duels.acceptsRequests(target)) openPlayers(p, menu.page);
            else openMenu(p, target);
            return;
        }
        switch (slot) {
            case 45 -> openPlayers(p, menu.page - 1);
            case 47 -> { p.closeInventory(); duels.showStats(p); }
            case 48 -> { p.closeInventory(); duels.showTop(p); }
            case 49 -> openPlayers(p, menu.page);
            case 50 -> { p.closeInventory(); duels.rematch(p); }
            case 51 -> { duels.toggle(p); openPlayers(p, menu.page); }
            case 53 -> openPlayers(p, menu.page + 1);
            default -> { }
        }
    }

    private void openMenu(Player p, Player target) {
        if (duels.duel(p) != null) return;
        Menu menu = new Menu(target.getUniqueId());
        menu.inventory = Bukkit.createInventory(menu, 27, Component.text("Kit wählen"));
        int slot = 0;
        for (String kit : kits()) {
            if (slot >= 27) break;
            Material icon = Material.matchMaterial(getConfig().getString("kits." + kit + ".icon", "CHEST"));
            ItemStack stack = new ItemStack(icon == null ? Material.CHEST : icon);
            ItemMeta meta = stack.getItemMeta();
            meta.displayName(Component.text(getConfig().getString("kits." + kit + ".name", kit), NamedTextColor.GOLD));
            stack.setItemMeta(meta);
            menu.kits.put(slot, kit);
            menu.inventory.setItem(slot++, stack);
        }
        p.openInventory(menu.inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof PlayerMenu players) {
            e.setCancelled(true);
            int slot = e.getRawSlot();
            if (slot >= 0 && slot < 54 && e.getWhoClicked() instanceof Player p) {
                // Inventare erst im nächsten Tick wechseln
                Bukkit.getScheduler().runTask(this, () -> clickPlayers(p, players, slot));
            }
            return;
        }
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        e.setCancelled(true);
        String kit = e.getRawSlot() < 27 ? menu.kits.get(e.getRawSlot()) : null;
        if (kit == null || !(e.getWhoClicked() instanceof Player p)) return;
        Bukkit.getScheduler().runTask(this, () -> {
            p.closeInventory();
            Player target = Bukkit.getPlayer(menu.target);
            if (target != null) duels.request(p, target, kit);
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        InventoryHolder holder = e.getView().getTopInventory().getHolder();
        if (holder instanceof Menu || holder instanceof PlayerMenu) e.setCancelled(true);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        Stream<String> options = Stream.empty();
        if (args.length == 1) {
            options = Stream.concat(Stream.of("accept", "deny", "leave", "stats", "top", "toggle", "rematch"),
                    Bukkit.getOnlinePlayers().stream()
                            .filter(o -> !(sender instanceof Player p) || p.canSee(o))
                            .map(Player::getName));
        } else if (args.length == 2) {
            options = kits().stream();
        }
        String start = args[args.length - 1].toLowerCase();
        return options.filter(o -> o.toLowerCase().startsWith(start)).toList();
    }
}
