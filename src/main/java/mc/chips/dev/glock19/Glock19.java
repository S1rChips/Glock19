package mc.chips.dev.glock19;

import org.bukkit.*;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.io.File;
import java.util.*;

public class Glock19 extends JavaPlugin implements Listener {

    FileConfiguration config = new FileConfiguration((Configuration) new File(getDataFolder(), "config.yml")) {
        @Override
        public String saveToString() {
            return "";
        }

        @Override
        public void loadFromString(String contents) throws InvalidConfigurationException {

        }

        @Override
        protected String buildHeader() {
            return "";
        }
    };

    private final int MAX_AMMO = config.getInt("maxAmmo");
    private final int RANGE = config.getInt("range");
    private final double DAMAGE = config.getDouble("damage");
    private final int COOLDOWN_TICKS = config.getInt("cooldown");
    private final Map<UUID, Integer> ammoMap = new HashMap<>();
    private final Set<UUID> reloading = new HashSet<>();
    private final Set<UUID> cooldown = new HashSet<>();
    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
    }
    private boolean isGlock(ItemStack item) {
        return item != null &&
                item.getType() == Material.DIAMOND_HOE &&
                item.hasItemMeta() &&
                item.getItemMeta().hasDisplayName() &&
                ChatColor.stripColor(item.getItemMeta().getDisplayName().toLowerCase()).contains("glock");
    }
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        Player player = e.getPlayer();
        if (!isGlock(player.getItemInHand())) return;
        UUID uuid = player.getUniqueId();
        switch (e.getAction()) {
            case LEFT_CLICK_AIR:
            case LEFT_CLICK_BLOCK:
                if (!reloading.contains(uuid) && ammoMap.getOrDefault(uuid, MAX_AMMO) < MAX_AMMO) {
                    reload(player);
                }
                break;
            case RIGHT_CLICK_AIR:
            case RIGHT_CLICK_BLOCK:
                if (reloading.contains(uuid)) {
                    player.sendMessage(ChatColor.RED + "Reloading...");
                    e.setCancelled(true);
                    return;
                }
                if (cooldown.contains(uuid)) {
                    player.sendMessage(ChatColor.RED + "Glock is on cooldown!");
                    e.setCancelled(true);
                    return;
                }
                int currentAmmo = ammoMap.getOrDefault(uuid, MAX_AMMO);
                if (currentAmmo <= 0) {
                    reload(player);
                    e.setCancelled(true);
                    return;
                }
                ammoMap.put(uuid, currentAmmo - 1);
                player.setLevel(ammoMap.get(uuid));
                shoot(player);
                // kosdown
                cooldown.add(uuid);
                new BukkitRunnable() {
                    @Override
                    public void run() {
                        cooldown.remove(uuid);
                    }
                }.runTaskLater(this, COOLDOWN_TICKS);
                break;
        }
    }
    private void shoot(final Player player) {
        final Location eye = player.getEyeLocation();
        final Vector direction = eye.getDirection().normalize();
        final World world = player.getWorld();
        new BukkitRunnable() {
            int ticks = 0;
            Location current = eye.clone();

            @Override
            public void run() {
                if (ticks > RANGE) {
                    cancel();
                    return;
                }
                current.add(direction);
                world.playEffect(current, Effect.SMOKE, 4);

                for (Entity entity : world.getNearbyEntities(current, 0.6, 0.6, 0.6)) {
                    if (entity instanceof Player && !entity.equals(player)) {
                        ((Player) entity).damage(DAMAGE, player);

                        world.playEffect(entity.getLocation().add(0, 1, 0), Effect.STEP_SOUND, Material.REDSTONE_BLOCK);

                        world.playSound(entity.getLocation(), Sound.ORB_PICKUP, 1f, 2f);
                        cancel();
                        return;
                    }
                }
                ticks++;
            }
        }.runTaskTimer(this, 0L, 1L);

        player.playSound(player.getLocation(), Sound.SUCCESSFUL_HIT, 1f, 1.5f);

        if (ammoMap.get(player.getUniqueId()) == 0) {
            reload(player);
        }
    }
    private void reload(final Player player) {
        final UUID uuid = player.getUniqueId();
        if (reloading.contains(uuid)) return;

        reloading.add(uuid);
        player.sendMessage(ChatColor.YELLOW + "Reloading...");

        new BukkitRunnable() {
            int progress = 0;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    reloading.remove(uuid);
                    cancel();
                    return;
                }

                player.setExp(progress / 20f);
                player.playSound(player.getLocation(), Sound.CLICK, 1f, 1f);

                progress++;
                if (progress > 20) {
                    ammoMap.put(uuid, MAX_AMMO);
                    player.setLevel(MAX_AMMO);
                    player.setExp(0f);
                    player.sendMessage(ChatColor.GREEN + "Reloaded!");
                    reloading.remove(uuid);
                    cancel();
                }
            }
        }.runTaskTimer(this, 0L, 2L);
    }
    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player) {
            Player player = (Player) e.getDamager();
            if (isGlock(player.getItemInHand())) {
                e.setCancelled(false);
            }
        }
    }
}