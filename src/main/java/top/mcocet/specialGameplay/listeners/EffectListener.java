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
import top.mcocet.specialGameplay.utils.EffectData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 效果绑定监听器
 *
 * - 周期性检查玩家物品栏，自动应用已绑定效果的物品
 * - 支持一个物品绑定多个效果
 * - Folia：单一全局定时任务，再通过玩家 EntityScheduler 在对应区域线程检查背包
 * - 普通 Paper/Bukkit 服务器使用 BukkitScheduler
 */
public class EffectListener implements Listener {

    private final SpecialGameplay plugin;
    private final ConfigManager configManager;
    private final boolean isFolia;

    // 当前周期任务（ScheduledTask 或 BukkitTask）
    private Object taskObject;

    // 记录本插件给玩家施加过的效果类型，用于退出时只清理本插件效果
    private final Map<UUID, Set<PotionEffectType>> appliedEffects = new ConcurrentHashMap<>();

    public EffectListener() {
        this.plugin = SpecialGameplay.getInstance();
        this.configManager = plugin.getConfigManager();
        this.isFolia = isFoliaServer();
    }

    /**
     * 检测是否为 Folia 服务器
     */
    private boolean isFoliaServer() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /**
     * 玩家加入时安排一次立即检查
     */
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!configManager.isEffectBindEnabled()) {
            return;
        }
        Player player = event.getPlayer();
        if (isFolia) {
            schedulePlayerCheck(player);
        } else {
            checkAndApplyEffects(player);
        }
    }

    /**
     * 玩家离开时清理记录，并按配置清除本插件施加的效果
     */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        Set<PotionEffectType> tracked = appliedEffects.remove(player.getUniqueId());

        // 只清除本插件施加过的效果，不影响其他来源的药水效果
        if (configManager.isEffectBindClearOnQuit() && tracked != null) {
            for (PotionEffectType type : tracked) {
                player.removePotionEffect(type);
            }
        }
    }

    /**
     * 启动检查任务（如果已有任务会先取消）
     */
    private void startTask() {
        stopTask();
        int interval = Math.max(1, configManager.getRefreshIntervalTicks());

        if (isFolia) {
            // 只启动一个全局定时任务，再为每个玩家提交实体任务
            taskObject = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, task -> {
                if (!configManager.isEffectBindEnabled()) {
                    return;
                }
                for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                    schedulePlayerCheck(onlinePlayer);
                }
            }, 1L, interval);
        } else {
            taskObject = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!configManager.isEffectBindEnabled()) {
                    return;
                }
                for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                    checkAndApplyEffects(onlinePlayer);
                }
            }, 1L, interval);
        }
    }

    private void schedulePlayerCheck(Player player) {
        player.getScheduler().run(plugin, task -> {
            if (player.isOnline() && configManager.isEffectBindEnabled()) {
                checkAndApplyEffects(player);
            }
        }, null);
    }

    private void stopTask() {
        if (taskObject instanceof ScheduledTask scheduledTask) {
            scheduledTask.cancel();
        } else if (taskObject instanceof BukkitTask bukkitTask) {
            bukkitTask.cancel();
        }
        taskObject = null;
    }

    /**
     * 获取需要检查的物品栏范围（按配置决定主手/整个背包）
     */
    private ItemStack[] getItemsToCheck(Player player) {
        if (configManager.isEffectBindCheckInventory()) {
            return player.getInventory().getContents();
        }
        return new ItemStack[]{ player.getInventory().getItemInMainHand() };
    }

    /**
     * 检查玩家物品栏并应用绑定的药水效果（必须在玩家所属线程执行）
     */
    private void checkAndApplyEffects(Player player) {
        if (!player.isOnline()) {
            return;
        }

        int duration = configManager.getEffectDurationTicks();
        int threshold = configManager.getRefreshThresholdTicks();
        ItemStack[] contents = getItemsToCheck(player);

        // 同类型效果取等级最高的
        Map<PotionEffectType, PotionEffect> toApply = new HashMap<>();

        for (ItemStack item : contents) {
            if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
                continue;
            }

            List<PotionEffect> boundEffects = EffectData.getBoundEffects(item);
            if (boundEffects == null || boundEffects.isEmpty()) {
                continue;
            }

            for (PotionEffect boundEffect : boundEffects) {
                // 黑名单中的效果不生效
                if (configManager.isEffectBlacklisted(boundEffect.getType())) {
                    continue;
                }

                PotionEffect existingEffect = player.getPotionEffect(boundEffect.getType());
                boolean shouldApply = existingEffect == null || existingEffect.getDuration() < threshold;
                if (!shouldApply) {
                    continue;
                }

                PotionEffect currentBest = toApply.get(boundEffect.getType());
                if (currentBest == null || boundEffect.getAmplifier() > currentBest.getAmplifier()) {
                    toApply.put(boundEffect.getType(), boundEffect);
                }
            }
        }

        if (toApply.isEmpty()) {
            return;
        }

        boolean showParticles = configManager.isEffectBindShowParticles();
        for (PotionEffect boundEffect : toApply.values()) {
            player.addPotionEffect(new PotionEffect(
                    boundEffect.getType(),
                    duration,
                    boundEffect.getAmplifier(),
                    true,
                    showParticles,
                    true
            ));
            appliedEffects.computeIfAbsent(player.getUniqueId(), k -> ConcurrentHashMap.newKeySet())
                    .add(boundEffect.getType());
        }

        if (showParticles) {
            player.getWorld().spawnParticle(Particle.WITCH,
                    player.getLocation().add(0, 1.0, 0), 15, 0.3, 0.3, 0.3, 0.01);
        }
    }

    /**
     * 启动/重启任务（用于插件启用时或运行时启用玩法）
     */
    public void startTasksForExistingPlayers() {
        startTask();
    }

    /**
     * 停止周期任务（用于运行时禁用玩法或插件禁用）
     */
    public void stopAllTasks() {
        stopTask();
    }
}
