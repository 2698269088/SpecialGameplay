package top.mcocet.specialGameplay.listeners;

import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import top.mcocet.specialGameplay.config.ConfigManager;
import top.mcocet.specialGameplay.utils.EffectData;

import java.util.*;

/**
 * 效果绑定监听器
 *
 * 移植自原版 BigEffect 插件的 EffectListener：
 * - 周期性检查玩家物品栏，自动应用已绑定效果的物品
 * - 支持一个物品绑定多个效果
 * - 兼容 Folia 多线程服务器（GlobalRegionScheduler + EntityScheduler）
 * - 普通 Paper/Bukkit 服务器使用 BukkitScheduler
 */
public class EffectListener implements Listener {

    private final ConfigManager configManager;
    private final Map<UUID, Object> playerSchedulers = new HashMap<>();
    private final boolean isFolia;

    public EffectListener() {
        this.configManager = top.mcocet.specialGameplay.SpecialGameplay.getInstance().getConfigManager();
        // 检测是否为 Folia 服务器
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
     * 玩家加入时开始检查物品栏
     */
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!configManager.isEffectBindEnabled()) {
            return;
        }
        Player player = event.getPlayer();
        // 启动该玩家的效果检查任务
        startPlayerTask(player);
    }

    /**
     * 玩家离开时停止任务
     */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        stopPlayerTask(player);

        // 是否在退出时清除绑定效果
        if (configManager.isEffectBindClearOnQuit()) {
            player.getActivePotionEffects().forEach(e -> player.removePotionEffect(e.getType()));
        }
    }

    /**
     * 启动玩家专属的效果检查任务
     */
    private void startPlayerTask(Player player) {
        UUID playerId = player.getUniqueId();

        // 如果已有任务，先停止
        stopPlayerTask(player);

        if (isFolia) {
            startFoliaPlayerTask(player, playerId);
        } else {
            startBukkitPlayerTask(player, playerId);
        }
    }

    /**
     * Folia 玩家任务 - 使用 GlobalRegionScheduler 定时，EntityScheduler 应用效果
     */
    private void startFoliaPlayerTask(Player player, UUID playerId) {
        try {
            // 获取 GlobalRegionScheduler: Bukkit.getServer().getGlobalRegionScheduler()
            Object globalScheduler = Bukkit.getServer().getClass().getMethod("getGlobalRegionScheduler").invoke(Bukkit.getServer());
            if (globalScheduler == null) {
                configManager.getPluginLogger().warning("[Folia] 无法获取全局区域调度器");
                return;
            }

            // 获取 runAtFixedRate 方法
            java.lang.reflect.Method runAtFixedRateMethod = globalScheduler.getClass().getMethod(
                "runAtFixedRate",
                org.bukkit.plugin.Plugin.class,
                java.util.function.Consumer.class,
                long.class,
                long.class
            );

            // 启动固定速率任务：延迟1tick开始，使用配置的刷新间隔
            int intervalTicks = configManager.getRefreshIntervalTicks();
            Object scheduledTask = runAtFixedRateMethod.invoke(
                globalScheduler,
                top.mcocet.specialGameplay.SpecialGameplay.getInstance(),
                (java.util.function.Consumer<Object>) (task) -> {
                    // 遍历所有在线玩家，检查物品栏（在全局线程安全读取）
                    for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                        checkAndScheduleEffects(onlinePlayer);
                    }
                },
                1L,   // 初始延迟：1 tick后执行（必须 > 0）
                Math.max(1L, intervalTicks)  // 周期：使用配置文件中的刷新间隔
            );

            playerSchedulers.put(playerId, scheduledTask);
        } catch (Exception e) {
            configManager.getPluginLogger().severe("[Folia] 启动任务失败: " + e.getMessage());
        }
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
     * 检查玩家物品栏，将需要应用的效果通过 EntityScheduler 提交到玩家所在区域线程执行
     * 支持一个物品绑定多个效果
     */
    private void checkAndScheduleEffects(Player player) {
        if (!player.isOnline()) return;

        ItemStack[] contents = getItemsToCheck(player);

        for (ItemStack item : contents) {
            if (item == null || item.getType().isAir() || !item.hasItemMeta()) continue;

            // 获取物品绑定的所有效果
            java.util.List<PotionEffect> boundEffects = EffectData.getBoundEffects(item);
            if (boundEffects == null || boundEffects.isEmpty()) continue;

            // 对每个绑定效果检查是否需要应用
            for (PotionEffect boundEffect : boundEffects) {
                // 黑名单中的效果不生效
                if (configManager.isEffectBlacklisted(boundEffect.getType())) {
                    continue;
                }

                PotionEffect existingEffect = player.getPotionEffect(boundEffect.getType());
                boolean shouldApply = false;

                if (existingEffect == null) {
                    shouldApply = true;
                } else if (existingEffect.getDuration() < configManager.getRefreshThresholdTicks()) {
                    shouldApply = true;
                }

                if (shouldApply) {
                    scheduleEffectOnPlayerThread(player, boundEffect);
                }
            }
        }
    }

    /**
     * 使用玩家 EntityScheduler 在正确的区域线程上应用药水效果
     * 注意：run(Plugin, Consumer<ScheduledTask>, Runnable) 中
     *       Consumer 是任务执行体，Runnable 是取消回调（可为 null）
     * 持续时间使用配置文件中的值
     */
    private void scheduleEffectOnPlayerThread(Player player, PotionEffect effect) {
        try {
            Object scheduler = player.getScheduler();
            if (scheduler == null) return;

            int duration = configManager.getEffectDurationTicks();

            java.lang.reflect.Method runMethod = scheduler.getClass().getMethod(
                "run",
                org.bukkit.plugin.Plugin.class,
                java.util.function.Consumer.class,
                java.lang.Runnable.class
            );

            runMethod.invoke(
                scheduler,
                top.mcocet.specialGameplay.SpecialGameplay.getInstance(),
                (java.util.function.Consumer<Object>) (task) -> {
                    // Consumer 是任务执行体，在实体所属区域线程执行
                    if (player.isOnline()) {
                        player.addPotionEffect(new PotionEffect(
                            effect.getType(), duration, effect.getAmplifier(), true, true, true
                        ));
                        // 是否显示应用效果粒子
                        if (configManager.isEffectBindShowParticles()) {
                            player.getWorld().spawnParticle(Particle.WITCH,
                                    player.getLocation().add(0, 1.0, 0), 15, 0.3, 0.3, 0.3, 0.01);
                        }
                    }
                },
                null  // Runnable 是取消回调，这里不需要
            );
        } catch (Exception e) {
            configManager.getPluginLogger().warning("[Folia] 通过 EntityScheduler 应用效果失败: " + e.getMessage());
        }
    }

    /**
     * Bukkit 玩家任务
     */
    private void startBukkitPlayerTask(Player player, UUID playerId) {
        if (isFolia) {
            configManager.getPluginLogger().warning("[Bukkit] Folia 环境不支持 BukkitScheduler，跳过任务创建");
            return;
        }
        org.bukkit.scheduler.BukkitRunnable task = new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline()) {
                    this.cancel();
                    return;
                }
                checkAndApplyEffects(player);
            }
        };

        task.runTaskTimer(top.mcocet.specialGameplay.SpecialGameplay.getInstance(), 0L, configManager.getRefreshIntervalTicks());
        playerSchedulers.put(playerId, task);
    }

    /**
     * 停止玩家的效果检查任务
     */
    private void stopPlayerTask(Player player) {
        UUID playerId = player.getUniqueId();
        Object schedulerOrTask = playerSchedulers.remove(playerId);

        if (schedulerOrTask != null) {
            if (schedulerOrTask instanceof org.bukkit.scheduler.BukkitRunnable) {
                ((org.bukkit.scheduler.BukkitRunnable) schedulerOrTask).cancel();
            }
            // Folia 任务会自动清理
        }
    }

    /**
     * 为所有当前在线玩家启动任务（用于插件启用时或运行时启用玩法）
     */
    public void startTasksForExistingPlayers() {
        Collection<? extends Player> onlinePlayers = Bukkit.getOnlinePlayers();
        for (Player player : onlinePlayers) {
            startPlayerTask(player);
        }
    }

    /**
     * 停止所有玩家的效果检查任务（用于运行时禁用玩法）
     */
    public void stopAllTasks() {
        for (Object schedulerOrTask : new ArrayList<>(playerSchedulers.values())) {
            if (schedulerOrTask instanceof org.bukkit.scheduler.BukkitRunnable) {
                ((org.bukkit.scheduler.BukkitRunnable) schedulerOrTask).cancel();
            }
            // Folia 任务通过反射调用 cancel
            try {
                schedulerOrTask.getClass().getMethod("cancel").invoke(schedulerOrTask);
            } catch (Exception ignored) {
            }
        }
        playerSchedulers.clear();
    }

    /**
     * 检查玩家物品栏并应用药水效果（Bukkit 环境使用）
     * 支持一个物品绑定多个效果
     */
    private void checkAndApplyEffects(Player player) {
        ItemStack[] contents = getItemsToCheck(player);

        for (ItemStack item : contents) {
            if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
                continue;
            }

            // 获取物品绑定的所有效果
            java.util.List<PotionEffect> boundEffects = EffectData.getBoundEffects(item);
            if (boundEffects == null || boundEffects.isEmpty()) {
                continue;
            }

            // 对每个绑定效果检查是否需要应用
            for (PotionEffect boundEffect : boundEffects) {
                // 黑名单中的效果不生效
                if (configManager.isEffectBlacklisted(boundEffect.getType())) {
                    continue;
                }

                PotionEffect existingEffect = player.getPotionEffect(boundEffect.getType());
                boolean shouldApply = false;

                if (existingEffect == null) {
                    shouldApply = true;
                } else if (existingEffect.getDuration() < configManager.getRefreshThresholdTicks()) {
                    shouldApply = true;
                }

                if (shouldApply) {
                    try {
                        PotionEffect newEffect = new PotionEffect(
                            boundEffect.getType(),
                            configManager.getEffectDurationTicks(),
                            boundEffect.getAmplifier(),
                            true,
                            true,
                            true
                        );
                        player.addPotionEffect(newEffect);
                        // 是否显示应用效果粒子
                        if (configManager.isEffectBindShowParticles()) {
                            player.getWorld().spawnParticle(Particle.WITCH,
                                    player.getLocation().add(0, 1.0, 0), 15, 0.3, 0.3, 0.3, 0.01);
                        }
                    } catch (Exception e) {
                        configManager.getPluginLogger().severe("[错误] 应用效果时发生异常: " + e.getMessage());
                    }
                }
            }
        }
    }
}
