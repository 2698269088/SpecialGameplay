package top.mcocet.specialGameplay.listeners;

import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;
import top.mcocet.specialGameplay.utils.RideManager;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class RideListener implements Listener {

    private final ConfigManager configManager;
    private final RideManager rideManager;
    private final Map<UUID, Long> cooldownMap = new ConcurrentHashMap<>();

    public RideListener() {
        this.configManager = SpecialGameplay.getInstance().getConfigManager();
        this.rideManager = RideManager.getInstance();
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        // 检查玩法是否启用
        if (!configManager.isRideEnabled()) {
            return;
        }

        // 检查是否右键点击玩家
        if (!(event.getRightClicked() instanceof Player)) {
            return;
        }

        Player rider = event.getPlayer();
        Player target = (Player) event.getRightClicked();

        // 不能骑自己
        if (rider.equals(target)) {
            return;
        }

        // 检查目标是否已经在被骑乘
        if (rideManager.isBeingRidden(target)) {
            return;
        }

        // 检查骑手是否已经骑在别人身上
        if (rideManager.isRiding(rider)) {
            return;
        }

        // 是否禁止骑乘正在下蹲的目标
        if (configManager.isRideDisallowSneakingTarget() && target.isSneaking()) {
            return;
        }

        // 检查冷却
        if (isOnCooldown(rider)) {
            return;
        }

        // 执行骑乘
        rideManager.startRiding(rider, target);

        // 播放音效
        if (configManager.isRidePlaySound()) {
            playRideSound(rider, target);
        }

        // 设置冷却
        setCooldown(rider);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerToggleSneak(PlayerToggleSneakEvent event) {
        if (!configManager.isRideEnabled()) {
            return;
        }

        if (!configManager.isRideSneakToDismount()) {
            return;
        }

        Player player = event.getPlayer();

        // 如果玩家正在骑乘别人，按下蹲键下马
        if (rideManager.isRiding(player) && event.isSneaking()) {
            rideManager.stopRiding(player);
            if (configManager.isRidePlaySound()) {
                playDismountSound(player);
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!configManager.isRideEnabled()) {
            return;
        }

        Player player = event.getPlayer();

        if (rideManager.isBeingRidden(player)) {
            // 被骑者移动时同步骑手位置
            rideManager.syncRiderToTarget(player);
        } else if (rideManager.isRiding(player)) {
            // 骑手不能离开被骑者太远
            rideManager.constrainRider(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        if (!configManager.isRideEnabled()) {
            return;
        }
        Player player = event.getPlayer();
        if (rideManager.isBeingRidden(player)) {
            // 传送完成后下一 tick 同步骑手
            player.getScheduler().run(SpecialGameplay.getInstance(), task -> {
                if (player.isOnline() && rideManager.isBeingRidden(player)) {
                    rideManager.syncRiderToTarget(player);
                }
            }, null);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (!configManager.isRideEnabled()) {
            return;
        }

        // 受伤时是否强制下马
        if (!configManager.isRideDismountOnDamage()) {
            return;
        }

        if (!(event.getEntity() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getEntity();

        // 如果骑手受伤，强制下马
        if (rideManager.isRiding(player)) {
            rideManager.stopRiding(player);
        }

        // 如果被骑乘者受伤，骑手强制下马
        if (rideManager.isBeingRidden(player)) {
            Player rider = rideManager.getRider(player);
            if (rider != null) {
                rideManager.stopRiding(rider);
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        cooldownMap.remove(player.getUniqueId());

        // 玩家退出时清除骑乘关系
        if (rideManager.isRiding(player)) {
            rideManager.stopRiding(player);
        }

        if (rideManager.isBeingRidden(player)) {
            Player rider = rideManager.getRider(player);
            if (rider != null) {
                rideManager.stopRiding(rider);
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerJoin(PlayerJoinEvent event) {
        // 清理该玩家的任何残留骑乘数据
        rideManager.clearPlayerData(event.getPlayer());
    }

    private void playRideSound(Player rider, Player target) {
        // 骑乘音效
        rider.getWorld().playSound(
                rider.getLocation(),
                Sound.ENTITY_HORSE_SADDLE,
                1.0f,
                1.0f
        );

        rider.getWorld().playSound(
            rider.getLocation(),
                Sound.ENTITY_PLAYER_ATTACK_SWEEP,
                0.8f,
                0.8f
        );
    }

    private void playDismountSound(Player player) {
        player.getWorld().playSound(
                player.getLocation(),
                Sound.ENTITY_HORSE_LAND,
                1.0f,
                1.0f
        );
    }

    private boolean isOnCooldown(Player player) {
        UUID uuid = player.getUniqueId();
        Long lastUse = cooldownMap.get(uuid);
        if (lastUse == null) {
            return false;
        }

        long currentTime = System.currentTimeMillis();
        int cooldownTicks = configManager.getRideCooldown();
        long cooldownMillis = cooldownTicks * 50L;

        return (currentTime - lastUse) < cooldownMillis;
    }

    private void setCooldown(Player player) {
        cooldownMap.put(player.getUniqueId(), System.currentTimeMillis());
    }
}
