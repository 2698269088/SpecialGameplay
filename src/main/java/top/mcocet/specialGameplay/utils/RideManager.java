package top.mcocet.specialGameplay.utils;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;
import top.mcocet.specialGameplay.SpecialGameplay;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class RideManager {

    private static RideManager instance;
    private final Map<UUID, UUID> riderMap = new ConcurrentHashMap<>(); // 骑手 -> 被骑者
    private final Map<UUID, UUID> riddenMap = new ConcurrentHashMap<>(); // 被骑者 -> 骑手
    private final Map<UUID, Boolean> originalAllowFlight = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> originalFlying = new ConcurrentHashMap<>();
    private final Map<UUID, Location> targetLastLocation = new ConcurrentHashMap<>();
    private final Map<UUID, Location> lastRiderSyncLocation = new ConcurrentHashMap<>();

    private RideManager() {}

    public static RideManager getInstance() {
        if (instance == null) {
            instance = new RideManager();
        }
        return instance;
    }

    /**
     * 开始骑乘
     * @param rider 骑手
     * @param target 被骑者
     */
    public void startRiding(Player rider, Player target) {
        UUID riderId = rider.getUniqueId();
        UUID targetId = target.getUniqueId();

        // 清除任何现有的骑乘关系
        if (riderMap.containsKey(riderId)) {
            stopRiding(rider);
        }

        // 如果目标正在被骑乘，先让当前骑手下马
        if (riddenMap.containsKey(targetId)) {
            UUID currentRiderId = riddenMap.get(targetId);
            Player currentRider = SpecialGameplay.getInstance().getServer().getPlayer(currentRiderId);
            if (currentRider != null && currentRider.isOnline()) {
                stopRiding(currentRider);
            } else {
                // 如果骑手不在线，直接清理数据
                riddenMap.remove(targetId);
                riderMap.remove(currentRiderId);
            }
        }

        // 建立骑乘关系
        riderMap.put(riderId, targetId);
        riddenMap.put(targetId, riderId);

        // 记录骑手原本的飞行状态，下马时恢复
        originalAllowFlight.put(riderId, rider.getAllowFlight());
        originalFlying.put(riderId, rider.isFlying());

        // 设置metadata标记
        rider.setMetadata("riding", new FixedMetadataValue(SpecialGameplay.getInstance(), true));
        target.setMetadata("beingRidden", new FixedMetadataValue(SpecialGameplay.getInstance(), true));

        Location targetLoc = target.getLocation().clone();
        targetLastLocation.put(targetId, targetLoc);
        lastRiderSyncLocation.put(targetId, targetLoc);

        // 将骑手传送到目标头上（异步传送，失败时不从异步线程同步传送）
        Location rideLoc = targetLoc.clone().add(0, SpecialGameplay.getInstance().getConfigManager().getRideHeightOffset(), 0);
        rider.teleportAsync(rideLoc);

        // 设置骑手为飞行模式防止掉落
        rider.setAllowFlight(true);
        rider.setFlying(true);
    }

    /**
     * 停止骑乘
     * @param rider 骑手
     */
    public void stopRiding(Player rider) {
        UUID riderId = rider.getUniqueId();

        if (!riderMap.containsKey(riderId)) {
            return;
        }

        UUID targetId = riderMap.get(riderId);
        Player target = SpecialGameplay.getInstance().getServer().getPlayer(targetId);

        // 移除metadata标记
        rider.removeMetadata("riding", SpecialGameplay.getInstance());
        if (target != null) {
            target.removeMetadata("beingRidden", SpecialGameplay.getInstance());
        }

        // 恢复骑手原来的飞行状态，避免插件赋予的飞行被永久保留
        Boolean hadFlight = originalAllowFlight.remove(riderId);
        Boolean wasFlying = originalFlying.remove(riderId);
        if (rider.getGameMode() != GameMode.CREATIVE && rider.getGameMode() != GameMode.SPECTATOR) {
            if (SpecialGameplay.getInstance().getConfigManager().isRideRestoreFlight()) {
                boolean allow = Boolean.TRUE.equals(hadFlight);
                rider.setAllowFlight(allow);
                rider.setFlying(allow && Boolean.TRUE.equals(wasFlying));
            } else if (!Boolean.TRUE.equals(hadFlight)) {
                // 原本不能飞行时，至少清除本插件临时授予的飞行
                rider.setAllowFlight(false);
                rider.setFlying(false);
            }
        }

        // 清除映射
        riderMap.remove(riderId);
        riddenMap.remove(targetId);
        targetLastLocation.remove(targetId);
        lastRiderSyncLocation.remove(targetId);

        if (!rider.isOnline()) {
            return;
        }

        // 将骑手传送回目标旁边（使用异步传送）
        if (target != null && target.isOnline()) {
            double offsetY = SpecialGameplay.getInstance().getConfigManager().getRideDismountOffsetY();
            double offsetZ = SpecialGameplay.getInstance().getConfigManager().getRideDismountOffsetZ();
            Location targetLoc = target.getLocation().add(0, offsetY, offsetZ);
            rider.teleportAsync(targetLoc);
        } else {
            Location targetLoc = rider.getLocation().add(0, 1, 0);
            rider.teleportAsync(targetLoc);
        }
    }

    /**
     * 停止骑乘（通过被骑者）
     * @param target 被骑者
     */
    public void stopRidingByTarget(Player target) {
        UUID targetId = target.getUniqueId();
        if (!riddenMap.containsKey(targetId)) {
            return;
        }

        UUID riderId = riddenMap.get(targetId);
        Player rider = SpecialGameplay.getInstance().getServer().getPlayer(riderId);
        if (rider != null && rider.isOnline()) {
            stopRiding(rider);
        } else {
            // 清理数据
            riddenMap.remove(targetId);
            riderMap.remove(riderId);
            originalAllowFlight.remove(riderId);
            originalFlying.remove(riderId);
            targetLastLocation.remove(targetId);
            lastRiderSyncLocation.remove(targetId);
            target.removeMetadata("beingRidden", SpecialGameplay.getInstance());
        }
    }

    /**
     * 检查玩家是否在骑乘别人
     */
    public boolean isRiding(Player player) {
        return riderMap.containsKey(player.getUniqueId());
    }

    /**
     * 检查玩家是否被骑乘
     */
    public boolean isBeingRidden(Player player) {
        return riddenMap.containsKey(player.getUniqueId());
    }

    /**
     * 获取骑手
     */
    public Player getRider(Player target) {
        UUID riderId = riddenMap.get(target.getUniqueId());
        if (riderId == null) {
            return null;
        }
        return SpecialGameplay.getInstance().getServer().getPlayer(riderId);
    }

    /**
     * 获取被骑者
     */
    public Player getTarget(Player rider) {
        UUID targetId = riderMap.get(rider.getUniqueId());
        if (targetId == null) {
            return null;
        }
        return SpecialGameplay.getInstance().getServer().getPlayer(targetId);
    }

    /**
     * 更新被骑者最后已知位置
     */
    public void updateTargetLocation(Player target) {
        if (isBeingRidden(target)) {
            targetLastLocation.put(target.getUniqueId(), target.getLocation().clone());
        }
    }

    /**
     * 被骑者移动时同步骑手到其头顶（带最小位移阈值，避免每次移动事件都传送）
     */
    public void syncRiderToTarget(Player target) {
        UUID targetId = target.getUniqueId();
        if (!isBeingRidden(target)) {
            return;
        }
        Location targetLoc = target.getLocation().clone();
        targetLastLocation.put(targetId, targetLoc);

        Location lastSync = lastRiderSyncLocation.get(targetId);
        if (lastSync != null && lastSync.getWorld() != null && lastSync.getWorld().equals(targetLoc.getWorld())
                && lastSync.distanceSquared(targetLoc) < 0.04) {
            return;
        }

        Player rider = getRider(target);
        if (rider == null || !rider.isOnline()) {
            return;
        }

        lastRiderSyncLocation.put(targetId, targetLoc);
        double heightOffset = SpecialGameplay.getInstance().getConfigManager().getRideHeightOffset();
        Location rideLoc = targetLoc.clone().add(0, heightOffset, 0);
        rider.teleportAsync(rideLoc);

        float yaw = targetLoc.getYaw();
        float pitch = targetLoc.getPitch();
        rider.getScheduler().run(SpecialGameplay.getInstance(), task -> {
            if (rider.isOnline()) {
                rider.setRotation(yaw, pitch);
            }
        }, null);
    }

    /**
     * 约束骑手不要离开被骑者太远（防止目标静止时骑手飞走）
     */
    public void constrainRider(Player rider) {
        UUID targetId = riderMap.get(rider.getUniqueId());
        if (targetId == null) {
            return;
        }
        Location targetLoc = targetLastLocation.get(targetId);
        if (targetLoc == null || targetLoc.getWorld() == null || !targetLoc.getWorld().equals(rider.getWorld())) {
            return;
        }
        double heightOffset = SpecialGameplay.getInstance().getConfigManager().getRideHeightOffset();
        Location desired = targetLoc.clone().add(0, heightOffset, 0);
        if (rider.getLocation().distanceSquared(desired) > 1.0) {
            rider.teleportAsync(desired);
        }
    }

    /**
     * 清理玩家数据
     */
    public void clearPlayerData(Player player) {
        UUID id = player.getUniqueId();

        // 如果玩家是骑手
        if (riderMap.containsKey(id)) {
            UUID targetId = riderMap.get(id);
            riddenMap.remove(targetId);
            riderMap.remove(id);
            targetLastLocation.remove(targetId);
            lastRiderSyncLocation.remove(targetId);
        }

        // 如果玩家是被骑者
        if (riddenMap.containsKey(id)) {
            UUID riderId = riddenMap.get(id);
            riderMap.remove(riderId);
            riddenMap.remove(id);
            originalAllowFlight.remove(riderId);
            originalFlying.remove(riderId);
            targetLastLocation.remove(id);
            lastRiderSyncLocation.remove(id);
        }

        originalAllowFlight.remove(id);
        originalFlying.remove(id);

        player.removeMetadata("riding", SpecialGameplay.getInstance());
        player.removeMetadata("beingRidden", SpecialGameplay.getInstance());
    }
}
