package top.mcocet.specialGameplay.utils;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;
import top.mcocet.specialGameplay.SpecialGameplay;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class RideManager {

    private static RideManager instance;
    private final Map<UUID, UUID> riderMap = new HashMap<>(); // 骑手 -> 被骑者
    private final Map<UUID, UUID> riddenMap = new HashMap<>(); // 被骑者 -> 骑手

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

        // 设置metadata标记
        rider.setMetadata("riding", new FixedMetadataValue(SpecialGameplay.getInstance(), true));
        target.setMetadata("beingRidden", new FixedMetadataValue(SpecialGameplay.getInstance(), true));

        // 将骑手传送到目标头上（使用异步传送）
        double heightOffset = SpecialGameplay.getInstance().getConfigManager().getRideHeightOffset();
        Location targetLoc = target.getLocation().add(0, heightOffset, 0);
        rider.teleportAsync(targetLoc).exceptionally(throwable -> {
            // 如果异步传送失败，尝试同步传送
            if (!(throwable instanceof UnsupportedOperationException)) {
                rider.teleport(targetLoc);
            }
            return null;
        });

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

        // 恢复骑手的飞行状态（可配置）
        if (SpecialGameplay.getInstance().getConfigManager().isRideRestoreFlight()
                && !rider.isOp() && rider.getGameMode() != org.bukkit.GameMode.CREATIVE) {
            rider.setAllowFlight(false);
            rider.setFlying(false);
        }

        // 清除映射
        riderMap.remove(riderId);
        if (target != null) {
            riddenMap.remove(targetId);
        }

        // 将骑手传送到目标旁边（使用异步传送）
        if (target != null && target.isOnline()) {
            double offsetY = SpecialGameplay.getInstance().getConfigManager().getRideDismountOffsetY();
            double offsetZ = SpecialGameplay.getInstance().getConfigManager().getRideDismountOffsetZ();
            Location targetLoc = target.getLocation().add(0, offsetY, offsetZ);
            rider.teleportAsync(targetLoc).exceptionally(throwable -> {
                if (!(throwable instanceof UnsupportedOperationException)) {
                    rider.teleport(targetLoc);
                }
                return null;
            });
        } else {
            // 如果目标不在线，传送到原地
            Location targetLoc = rider.getLocation().add(0, 1, 0);
            rider.teleportAsync(targetLoc).exceptionally(throwable -> {
                if (!(throwable instanceof UnsupportedOperationException)) {
                    rider.teleport(targetLoc);
                }
                return null;
            });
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
     * 清理玩家数据
     */
    public void clearPlayerData(Player player) {
        UUID id = player.getUniqueId();

        // 如果玩家是骑手
        if (riderMap.containsKey(id)) {
            UUID targetId = riderMap.get(id);
            riddenMap.remove(targetId);
            riderMap.remove(id);
        }

        // 如果玩家是被骑者
        if (riddenMap.containsKey(id)) {
            UUID riderId = riddenMap.get(id);
            riderMap.remove(riderId);
            riddenMap.remove(id);
        }

        player.removeMetadata("riding", SpecialGameplay.getInstance());
        player.removeMetadata("beingRidden", SpecialGameplay.getInstance());
    }
}