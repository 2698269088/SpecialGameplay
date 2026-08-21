package top.mcocet.specialGameplay.listeners;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 贴贴玩法监听器
 *
 * 两个玩家互相靠近（距离不超过配置值）并持续靠近超过配置时长时，双方头上持续生成爱心粒子。
 * - 排除旁观者模式（SPECTATOR）玩家
 * - 周期性检查使用 GlobalRegionScheduler（Folia）/ BukkitScheduler（普通服务器）
 */
public class LoveListener {

    private final SpecialGameplay plugin;
    private final ConfigManager configManager;

    // 当前周期检查任务（Folia 任务对象或 BukkitRunnable），用于运行时启停
    private Object loveTask;

    // 记录每对玩家连续靠近的累计时长（ticks），key 为排序后的 "uuid1:uuid2"
    private final Map<String, Long> pairCloseTicks = new ConcurrentHashMap<>();

    private final boolean isFolia;

    public LoveListener() {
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
     * 启动周期检查任务（插件启用时调用）
     */
    public void startTasks() {
        // 防止重复启动多个检查任务（reload / toggle 时可能重复调用）
        stopTasks();
        int interval = configManager.getLoveCheckInterval();
        if (isFolia) {
            startFoliaTask(interval);
        } else {
            startBukkitTask(interval);
        }
    }

    /**
     * 停止贴贴玩法的周期检查任务（用于运行时禁用玩法）
     */
    public void stopTasks() {
        if (loveTask != null) {
            if (loveTask instanceof org.bukkit.scheduler.BukkitRunnable) {
                ((org.bukkit.scheduler.BukkitRunnable) loveTask).cancel();
            }
            // Folia 任务通过反射调用 cancel
            try {
                loveTask.getClass().getMethod("cancel").invoke(loveTask);
            } catch (Exception ignored) {
            }
            loveTask = null;
            // 清除累计的靠近时长记录，重新启用后重新计时
            pairCloseTicks.clear();
        }
    }

    /**
     * Folia：使用 GlobalRegionScheduler 进行全局周期检查
     */
    private void startFoliaTask(int interval) {
        try {
            Object globalScheduler = Bukkit.getServer().getClass().getMethod("getGlobalRegionScheduler").invoke(Bukkit.getServer());
            java.lang.reflect.Method runMethod = globalScheduler.getClass().getMethod(
                    "runAtFixedRate",
                    org.bukkit.plugin.Plugin.class,
                    java.util.function.Consumer.class,
                    long.class,
                    long.class);
            Object scheduledTask = runMethod.invoke(globalScheduler, plugin,
                    (java.util.function.Consumer<Object>) task -> checkPairs(),
                    1L, Math.max(1L, interval));
            this.loveTask = scheduledTask;
        } catch (Exception e) {
            configManager.getPluginLogger().severe("[Folia] 贴贴玩法检查任务启动失败: " + e.getMessage());
        }
    }

    /**
     * 普通服务器：使用 BukkitScheduler 进行周期检查
     */
    private void startBukkitTask(int interval) {
        org.bukkit.scheduler.BukkitRunnable task = new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                checkPairs();
            }
        };
        task.runTaskTimer(plugin, 1L, Math.max(1L, interval));
        this.loveTask = task;
    }

    /**
     * 周期检查：扫描所有互相靠近的玩家配对，持续靠近时间超过配置值时生成爱心粒子
     */
    private void checkPairs() {
        if (!configManager.isLoveEnabled()) {
            return;
        }

        double maxDistance = configManager.getLoveMaxDistance();
        long requiredTicks = configManager.getLoveDurationSeconds() * 20L;
        int interval = configManager.getLoveCheckInterval();
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
        // 本次检查中满足条件的配对 key，用于清理不再靠近的配对
        Set<String> currentPairs = new HashSet<>();

        // 两两配对检查
        for (int i = 0; i < players.size(); i++) {
            for (int j = i + 1; j < players.size(); j++) {
                Player p1 = players.get(i);
                Player p2 = players.get(j);

                if (!p1.isOnline() || !p2.isOnline()) {
                    continue;
                }
                // 排除旁观者模式玩家
                if (p1.getGameMode() == GameMode.SPECTATOR || p2.getGameMode() == GameMode.SPECTATOR) {
                    continue;
                }
                // 跨世界跳过
                if (!p1.getWorld().equals(p2.getWorld())) {
                    continue;
                }
                // 距离超过配置值则跳过
                if (p1.getLocation().distance(p2.getLocation()) > maxDistance) {
                    continue;
                }

                // 持续靠近：累加该配对的靠近时长（每次检查经过 interval ticks）
                String key = buildPairKey(p1, p2);
                currentPairs.add(key);
                long accumulated = pairCloseTicks.getOrDefault(key, 0L) + interval;
                pairCloseTicks.put(key, accumulated);

                // 靠近时长达到配置要求后才生成爱心粒子
                if (accumulated >= requiredTicks) {
                    spawnHearts(p1);
                    spawnHearts(p2);
                }
            }
        }

        // 清理本次检查中已不再满足条件的配对，下次靠近重新计时
        pairCloseTicks.keySet().removeIf(key -> !currentPairs.contains(key));
    }

    /**
     * 生成排序后的配对 key（"uuid1:uuid2"），保证配对顺序无关
     */
    private String buildPairKey(Player p1, Player p2) {
        UUID a = p1.getUniqueId();
        UUID b = p2.getUniqueId();
        return a.compareTo(b) < 0 ? a + ":" + b : b + ":" + a;
    }

    /**
     * 在玩家头上生成爱心粒子
     */
    private void spawnHearts(Player player) {
        Location loc = player.getLocation().add(0, 2.2, 0);
        player.getWorld().spawnParticle(Particle.HEART, loc, 3, 0.3, 0.3, 0.3, 0.01);
    }
}
