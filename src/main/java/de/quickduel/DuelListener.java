package de.quickduel;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;

final class DuelListener implements Listener {
    private final QuickDuelPlugin plugin;
    private final DuelManager duels;

    DuelListener(QuickDuelPlugin plugin, DuelManager duels) {
        this.plugin = plugin;
        this.duels = duels;
    }

    private void block(Player p, Cancellable e) {
        if (duels.duel(p) != null) e.setCancelled(true);
    }

    private void blockInCountdown(Player p, Cancellable e) {
        DuelManager.Duel d = duels.duel(p);
        if (d != null && !d.fighting) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent e) {
        Entity source = e.getDamageSource().getCausingEntity();
        DuelManager.Duel attackerDuel = source instanceof Player a ? duels.duel(a) : null;
        if (!(e.getEntity() instanceof Player victim)) {
            if (attackerDuel != null) e.setCancelled(true);
            return;
        }
        DuelManager.Duel d = duels.duel(victim);
        if (d == null && e.getCause() == EntityDamageEvent.DamageCause.FALL && duels.isFallSafe(victim)) {
            e.setCancelled(true);
            return;
        }
        // Treffer zwischen den Gegnern auch in geschützten Gebieten erlauben
        if (d != null && d.fighting && !d.over && source instanceof Player a && a.equals(d.other(victim))) {
            e.setCancelled(false);
        }
        if (e.isCancelled()) return;
        if (d == null) {
            if (attackerDuel != null) e.setCancelled(true); // Duellanten treffen keine Außenstehenden
            return;
        }
        // Außenstehende dürfen nicht eingreifen
        if (!d.fighting || d.over || (source != null && !source.equals(victim) && !source.equals(d.other(victim)))) {
            e.setCancelled(true);
            return;
        }
        boolean totem = victim.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || victim.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
        if (!totem && e.getFinalDamage() >= victim.getHealth()) {
            e.setCancelled(true); // niemand stirbt wirklich
            duels.finishLater(d, d.other(victim));
        }
    }

    // Notfall, z. B. /kill durch einen Admin: keine Drops
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        DuelManager.Duel d = duels.duel(e.getPlayer());
        if (d == null) return;
        e.getDrops().clear();
        e.setKeepInventory(true);
        e.setDroppedExp(0);
        e.setKeepLevel(true);
        duels.finishLater(d, d.other(e.getPlayer()));
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && duels.duel(p) == null) Snapshot.restore(plugin, p);
        }, 2L);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (!e.getPlayer().isDead()) Snapshot.restore(plugin, e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { duels.quit(e.getPlayer()); }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (e.hasChangedPosition()) blockInCountdown(e.getPlayer(), e);
    }

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent e) { blockInCountdown(e.getPlayer(), e); }

    @EventHandler
    public void onLaunch(ProjectileLaunchEvent e) {
        Projectile projectile = e.getEntity();
        if (!(projectile.getShooter() instanceof Player p)) return;
        DuelManager.Duel d = duels.duel(p);
        if (d == null) return;
        if (!d.fighting) { e.setCancelled(true); return; }
        if (projectile instanceof AbstractArrow arrow) arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        d.projectiles.add(projectile);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        DuelManager.Duel d = duels.duel(e.getPlayer());
        if (d == null) return;
        e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        if (!d.fighting) e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
    }

    @EventHandler public void onEntity(PlayerInteractEntityEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void onEntityAt(PlayerInteractAtEntityEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void onArmorStand(PlayerArmorStandManipulateEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void onDrop(PlayerDropItemEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void onBreak(BlockBreakEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void onPlace(BlockPlaceEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void onBucketOut(PlayerBucketEmptyEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void onBucketIn(PlayerBucketFillEvent e) { block(e.getPlayer(), e); }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p) block(p, e);
    }

    @EventHandler
    public void onArrowPickup(PlayerPickupArrowEvent e) { block(e.getPlayer(), e); }

    @EventHandler
    public void onOpen(InventoryOpenEvent e) {
        if (e.getPlayer() instanceof Player p) block(p, e);
    }

    // Wurftränke, Trankwolken und Angeln von Außenstehenden wirken nicht
    private boolean outsider(Object source, Entity target) {
        if (!(target instanceof Player victim)) return false;
        DuelManager.Duel d = duels.duel(victim);
        DuelManager.Duel other = source instanceof Player p ? duels.duel(p) : null;
        if (d == null) return other != null; // Duellanten treffen keine Außenstehenden
        return !victim.equals(source) && !d.other(victim).equals(source);
    }

    @EventHandler
    public void onSplash(PotionSplashEvent e) {
        for (var target : e.getAffectedEntities()) {
            if (outsider(e.getEntity().getShooter(), target)) e.setIntensity(target, 0);
        }
    }

    @EventHandler
    public void onCloud(AreaEffectCloudApplyEvent e) {
        e.getAffectedEntities().removeIf(target -> outsider(e.getEntity().getSource(), target));
    }

    @EventHandler
    public void onFish(PlayerFishEvent e) {
        if (e.getCaught() != null && outsider(e.getPlayer(), e.getCaught())) e.setCancelled(true);
    }

    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (duels.duel(e.getPlayer()) == null) return;
        String cmd = e.getMessage().split(" ")[0].toLowerCase();
        if (cmd.equals("/quickduel") || cmd.equals("/qd") || cmd.equals("/quckduel")) return;
        e.setCancelled(true);
        DuelManager.msg(e.getPlayer(), "Befehle sind im Duell gesperrt. Aufgeben: /qd leave", NamedTextColor.RED);
    }
}
