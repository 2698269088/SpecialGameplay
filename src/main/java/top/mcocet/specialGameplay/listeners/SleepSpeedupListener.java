package top.mcocet.specialGameplay.listeners;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerBedLeaveEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.TimeSkipEvent;
import org.bukkit.scheduler.BukkitTask;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 睡觉加速夜晚玩法
 *
 * 当世界中睡觉人数达到要求时，不再瞬间跳过夜晚，而是按比例加速世界时间流逝。
 * 通过 GlobalRegionScheduler 修改世界时间，兼容 Folia。
 */
public class SleepSpeedupListener implements Listener {

    private final SpecialGameplay plugin;
    private final ConfigManager configManager;
    private final boolean isFolia;

    private Object taskObject;

    // 玩家 -> 所在世界名（小写）
    private final Map<UUID, String> playerWorlds = new ConcurrentHashMap<>();
    // 世界名 -> 正在睡觉的玩家
    private final Map<String, Set<UUID>> sleepingByWorld = new ConcurrentHashMap<>();
    // 提示冷却
    private final Map<UUID, Long> lastInform = new ConcurrentHashMap<>();

    public SleepSpeedupListener() {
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

    private String worldKey(World world) {
        return world.getName().toLowerCase();
    }

    private boolean isEligibleWorld(World world) {
        return world.getEnvironment() == World.Environment.NORMAL
                && configManager.isSleepSpeedupWorld(world.getName());
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        registerPlayer(player);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        playerWorlds.remove(uuid);
        sleepingByWorld.values().forEach(set -> set.remove(uuid));
        lastInform.remove(uuid);
    }

    @EventHandler
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        sleepingByWorld.values().forEach(set -> set.remove(uuid));
        playerWorlds.put(uuid, worldKey(player.getWorld()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBedEnter(PlayerBedEnterEvent event) {
        if (!configManager.isSleepSpeedupEnabled()) {
            return;
        }
        try {
            if (event.getBedEnterResult() != PlayerBedEnterEvent.BedEnterResult.OK) {
                return;
            }
        } catch (Throwable ignored) {
        }
        Player player = event.getPlayer();
        World world = player.getWorld();
        if (!isEligibleWorld(world)) {
            return;
        }
        if (configManager.isSleepSpeedupOnlyDuringNight()
                && world.getTime() < configManager.getSleepSpeedupNightStartsAt()) {
            return;
        }

        UUID uuid = player.getUniqueId();
        playerWorlds.put(uuid, worldKey(world));
        Set<UUID> sleeping = sleepingByWorld.computeIfAbsent(worldKey(world), k -> ConcurrentHashMap.newKeySet());
        sleeping.add(uuid);

        int total = countOnlineInWorld(worldKey(world));
        int required = configManager.getSleepSpeedupRequiredSleepers(total);
        int sleepingCount = sleeping.size();
        if (configManager.isSleepSpeedupInform() && sleepingCount < required) {
            informPlayer(player, sleepingCount, required);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBedLeave(PlayerBedLeaveEvent event) {
        removeSleeping(event.getPlayer().getUniqueId());
    }

    /**
     * 阻止原版直接跳过夜晚，由本玩法逐渐加速
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTimeSkip(TimeSkipEvent event) {
        if (!configManager.isSleepSpeedupEnabled()) {
            return;
        }
        if (event.getSkipReason() != TimeSkipEvent.SkipReason.NIGHT_SKIP) {
            return;
        }
        World world = event.getWorld();
        if (!isEligibleWorld(world)) {
            return;
        }
        event.setCancelled(true);
    }

    private void removeSleeping(UUID uuid) {
        sleepingByWorld.values().forEach(set -> set.remove(uuid));
    }

    private void registerPlayer(Player player) {
        UUID uuid = player.getUniqueId();
        String key = worldKey(player.getWorld());
        playerWorlds.put(uuid, key);
        if (player.isSleeping()) {
            sleepingByWorld.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet()).add(uuid);
        }
    }

    private int countOnlineInWorld(String worldKey) {
        int count = 0;
        for (String key : playerWorlds.values()) {
            if (key.equals(worldKey)) {
                count++;
            }
        }
        return count;
    }

    private void informPlayer(Player player, int sleeping, int required) {
        long now = System.currentTimeMillis();
        Long last = lastInform.get(player.getUniqueId());
        long delayMs = configManager.getSleepSpeedupInformDelaySeconds() * 1000L;
        if (last != null && now - last < delayMs) {
            return;
        }
        lastInform.put(player.getUniqueId(), now);
        player.sendActionBar(ChatColor.YELLOW + "需要 " + required + " 人睡觉加速夜晚（当前 " + sleeping + " 人）");
    }

    public void startTasks() {
        stopAllTasks();
        if (!configManager.isSleepSpeedupEnabled()) {
            return;
        }
        // 初始化当前在线玩家数据
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isFolia) {
                player.getScheduler().run(plugin, task -> registerPlayer(player), null);
            } else {
                registerPlayer(player);
            }
        }
        if (isFolia) {
            taskObject = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, task -> tick(), 1L, 1L);
        } else {
            taskObject = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        }
    }

    public void stopAllTasks() {
        if (taskObject instanceof ScheduledTask scheduledTask) {
            scheduledTask.cancel();
        } else if (taskObject instanceof BukkitTask bukkitTask) {
            bukkitTask.cancel();
        }
        taskObject = null;
        playerWorlds.clear();
        sleepingByWorld.clear();
        lastInform.clear();
    }

    private void tick() {
        if (!configManager.isSleepSpeedupEnabled()) {
            return;
        }
        for (World world : Bukkit.getWorlds()) {
            if (!isEligibleWorld(world)) {
                continue;
            }
            String key = worldKey(world);
            long time = world.getTime();
            if (configManager.isSleepSpeedupOnlyDuringNight()
                    && time < configManager.getSleepSpeedupNightStartsAt()) {
                continue;
            }
            Set<UUID> sleeping = sleepingByWorld.get(key);
            if (sleeping == null || sleeping.isEmpty()) {
                continue;
            }
            int total = countOnlineInWorld(key);
            if (total <= 0) {
                continue;
            }
            int sleepingCount = sleeping.size();
            int required = configManager.getSleepSpeedupRequiredSleepers(total);
            if (sleepingCount < required) {
                continue;
            }

            int speed = (int) ((double) configManager.getSleepSpeedupBaseSpeed() * sleepingCount / total);
            speed = Math.max(configManager.getSleepSpeedupMinSpeed(), speed);
            long newTime = (time + speed) % 24000L;
            world.setTime(newTime);
        }
    }
}
