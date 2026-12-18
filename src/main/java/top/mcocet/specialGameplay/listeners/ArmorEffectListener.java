package top.mcocet.specialGameplay.listeners;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;
import top.mcocet.specialGameplay.utils.ArmorEffectData;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 护甲药水效果监听器
 *
 * 周期性检查玩家穿戴的四件护甲，应用写入在护甲上的药水效果；
 * 脱下护甲后不再刷新，效果到期自动消失。
 */
public class ArmorEffectListener implements Listener {

    private final SpecialGameplay plugin;
    private final ConfigManager configManager;
    private final boolean isFolia;

    private Object taskObject;
    private final Map<UUID, Set<PotionEffectType>> appliedEffects = new ConcurrentHashMap<>();

    public ArmorEffectListener() {
        this.plugin = SpecialGameplay.getInstance();
        this.configManager = plugin.getConfigManager();
        this.isFolia = isFoliaServer();
    }

    private boolean isFoliaServer() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!configManager.isArmorEffectsEnabled()) {
            return;
        }
        Player player = event.getPlayer();
        if (isFolia) {
            player.getScheduler().run(plugin, task -> checkAndApply(player), null);
        } else {
            checkAndApply(player);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        appliedEffects.remove(event.getPlayer().getUniqueId());
    }

    public void startTasks() {
        stopAllTasks();
        if (!configManager.isArmorEffectsEnabled()) {
            return;
        }
        int interval = Math.max(1, configManager.getArmorEffectRefreshIntervalTicks());
        if (isFolia) {
            taskObject = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, task -> {
                if (!configManager.isArmorEffectsEnabled()) {
                    return;
                }
                for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                    onlinePlayer.getScheduler().run(plugin, t -> {
                        if (onlinePlayer.isOnline() && configManager.isArmorEffectsEnabled()) {
                            checkAndApply(onlinePlayer);
                        }
                    }, null);
                }
            }, 1L, interval);
        } else {
            taskObject = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!configManager.isArmorEffectsEnabled()) {
                    return;
                }
                for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                    checkAndApply(onlinePlayer);
                }
            }, 1L, interval);
        }
    }

    public void stopAllTasks() {
        if (taskObject instanceof ScheduledTask scheduledTask) {
            scheduledTask.cancel();
        } else if (taskObject instanceof BukkitTask bukkitTask) {
            bukkitTask.cancel();
        }
        taskObject = null;
    }

    private void checkAndApply(Player player) {
        if (!player.isOnline()) {
            return;
        }

        int duration = configManager.getArmorEffectDurationTicks();
        int threshold = configManager.getArmorEffectRefreshThresholdTicks();
        Map<PotionEffectType, PotionEffect> toApply = new HashMap<>();

        for (ItemStack armor : player.getInventory().getArmorContents()) {
            if (armor == null || armor.getType().isAir()) {
                continue;
            }
            List<PotionEffect> effects = ArmorEffectData.getBoundEffects(armor);
            if (effects == null || effects.isEmpty()) {
                continue;
            }
            for (PotionEffect bound : effects) {
                if (configManager.isArmorEffectBlacklisted(bound.getType())) {
                    continue;
                }
                PotionEffect existing = player.getPotionEffect(bound.getType());
                if (existing != null && existing.getDuration() >= threshold) {
                    continue;
                }
                PotionEffect best = toApply.get(bound.getType());
                if (best == null || bound.getAmplifier() > best.getAmplifier()) {
                    toApply.put(bound.getType(), bound);
                }
            }
        }

        if (toApply.isEmpty()) {
            return;
        }

        boolean showParticles = configManager.isArmorEffectShowParticles();
        Set<PotionEffectType> tracked = appliedEffects.computeIfAbsent(
                player.getUniqueId(), k -> ConcurrentHashMap.newKeySet());

        for (PotionEffect bound : toApply.values()) {
            player.addPotionEffect(new PotionEffect(
                    bound.getType(),
                    duration,
                    bound.getAmplifier(),
                    true,
                    showParticles,
                    true
            ));
            tracked.add(bound.getType());
        }

        if (showParticles) {
            player.getWorld().spawnParticle(Particle.ENCHANT,
                    player.getLocation().add(0, 1.0, 0), 15, 0.5, 0.8, 0.5, 0.2);
        }
    }
}
