package top.mcocet.specialGameplay.listeners;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 贴贴玩法监听器
 *
 * 两个玩家互相靠近（距离不超过配置值）并持续靠近超过配置时长时，双方头上持续生成爱心粒子。
 * - 排除旁观者模式（SPECTATOR）玩家
 * - Folia 下先在各自实体线程采集位置快照，再汇总计算并回到实体线程生成粒子
 * - 持续时长按真实经过时间计算，不受服务器卡顿影响
 */
public class LoveListener {

    private final SpecialGameplay plugin;
    private final ConfigManager configManager;

    // 当前周期检查任务（ScheduledTask 或 BukkitTask），用于运行时启停
    private Object taskObject;

    // 记录每对玩家连续靠近的累计时长（ticks），key 为排序后的 "uuid1:uuid2"
    private final Map<String, Long> pairCloseTicks = new ConcurrentHashMap<>();

    private long lastCheckMillis = 0L;

    private final boolean isFolia;

    private record PlayerSnapshot(UUID uuid, World world, Location location, boolean spectator) {
    }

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
        int interval = Math.max(1, configManager.getLoveCheckInterval());
        if (isFolia) {
            taskObject = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, task -> {
                if (!configManager.isLoveEnabled()) {
                    return;
                }
                collectAndProcessFolia();
            }, 1L, interval);
        } else {
            taskObject = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!configManager.isLoveEnabled()) {
                    return;
                }
                collectAndProcessBukkit();
            }, 1L, interval);
        }
    }

    /**
     * 停止贴贴玩法的周期检查任务（用于运行时禁用玩法）
     */
    public void stopTasks() {
        if (taskObject instanceof ScheduledTask scheduledTask) {
            scheduledTask.cancel();
        } else if (taskObject instanceof BukkitTask bukkitTask) {
            bukkitTask.cancel();
        }
        taskObject = null;
        pairCloseTicks.clear();
        lastCheckMillis = 0L;
    }

    /**
     * 普通服务器：主线程直接采集并计算
     */
    private void collectAndProcessBukkit() {
        Map<UUID, PlayerSnapshot> snapshot = new ConcurrentHashMap<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            snapshot.put(player.getUniqueId(), new PlayerSnapshot(
                    player.getUniqueId(),
                    player.getWorld(),
                    player.getLocation().clone(),
                    player.getGameMode() == GameMode.SPECTATOR));
        }
        processSnapshot(snapshot);
    }

    /**
     * Folia：在各自实体线程采集位置快照，全部完成后汇总计算
     */
    private void collectAndProcessFolia() {
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
        Map<UUID, PlayerSnapshot> snapshot = new ConcurrentHashMap<>();

        if (players.isEmpty()) {
            processSnapshot(snapshot);
            return;
        }

        AtomicInteger pending = new AtomicInteger(players.size());
        for (Player player : players) {
            UUID playerId = player.getUniqueId();
            AtomicBoolean completed = new AtomicBoolean(false);
            Runnable complete = () -> {
                if (completed.compareAndSet(false, true) && pending.decrementAndGet() == 0) {
                    // 在全局线程汇总计算，避免多个区域线程并发处理
                    Bukkit.getGlobalRegionScheduler().run(plugin, task -> processSnapshot(snapshot));
                }
            };
            try {
                ScheduledTask scheduled = player.getScheduler().run(plugin, task -> {
                    if (player.isOnline()) {
                        snapshot.put(playerId, new PlayerSnapshot(
                                playerId,
                                player.getWorld(),
                                player.getLocation().clone(),
                                player.getGameMode() == GameMode.SPECTATOR));
                    }
                    complete.run();
                }, complete);
                if (scheduled == null) {
                    complete.run();
                }
            } catch (Exception e) {
                complete.run();
            }
        }
    }

    /**
     * 基于快照扫描所有互相靠近的玩家配对，持续靠近时间超过配置值时生成爱心粒子
     */
    private void processSnapshot(Map<UUID, PlayerSnapshot> snapshot) {
        long now = System.currentTimeMillis();
        long elapsedTicks;
        if (lastCheckMillis == 0L) {
            elapsedTicks = configManager.getLoveCheckInterval();
        } else {
            elapsedTicks = Math.max(1L, (now - lastCheckMillis) * 20L / 1000L);
        }
        lastCheckMillis = now;

        double maxDistance = configManager.getLoveMaxDistance();
        double maxDistanceSquared = maxDistance * maxDistance;
        long requiredTicks = configManager.getLoveDurationSeconds() * 20L;
        List<PlayerSnapshot> players = new ArrayList<>(snapshot.values());
        Set<String> currentPairs = new HashSet<>();

        for (int i = 0; i < players.size(); i++) {
            for (int j = i + 1; j < players.size(); j++) {
                PlayerSnapshot p1 = players.get(i);
                PlayerSnapshot p2 = players.get(j);

                if (p1.spectator() || p2.spectator()) {
                    continue;
                }
                if (!p1.world().equals(p2.world())) {
                    continue;
                }
                if (p1.location().distanceSquared(p2.location()) > maxDistanceSquared) {
                    continue;
                }

                String key = buildPairKey(p1.uuid(), p2.uuid());
                currentPairs.add(key);
                long accumulated = pairCloseTicks.getOrDefault(key, 0L) + elapsedTicks;
                pairCloseTicks.put(key, accumulated);

                if (accumulated >= requiredTicks) {
                    spawnHeartsFor(p1.uuid());
                    spawnHeartsFor(p2.uuid());
                }
            }
        }

        // 清理不再满足条件的配对，下次靠近重新计时
        pairCloseTicks.keySet().removeIf(key -> !currentPairs.contains(key));
    }

    /**
     * 生成排序后的配对 key（"uuid1:uuid2"），保证配对顺序无关
     */
    private String buildPairKey(UUID a, UUID b) {
        return a.compareTo(b) < 0 ? a + ":" + b : b + ":" + a;
    }

    private void spawnHeartsFor(UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !player.isOnline()) {
            return;
        }
        if (isFolia) {
            player.getScheduler().run(plugin, task -> spawnHearts(player), null);
        } else {
            spawnHearts(player);
        }
    }

    /**
     * 在玩家头上生成爱心粒子（必须在玩家所属线程执行）
     */
    private void spawnHearts(Player player) {
        if (!player.isOnline()) {
            return;
        }
        Location loc = player.getLocation().add(0, 2.2, 0);
        player.getWorld().spawnParticle(Particle.HEART, loc, 3, 0.3, 0.3, 0.3, 0.01);
    }
}
