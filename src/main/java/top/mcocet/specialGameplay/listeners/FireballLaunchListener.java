package top.mcocet.specialGameplay.listeners;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.SmallFireball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.util.Vector;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class FireballLaunchListener implements Listener {

    private static final String FIREBALL_META = "specialgameplay_fireball";

    private final SpecialGameplay plugin;
    private final ConfigManager configManager;
    private final Map<UUID, Long> cooldownMap = new ConcurrentHashMap<>();

    public FireballLaunchListener() {
        this.plugin = SpecialGameplay.getInstance();
        this.configManager = plugin.getConfigManager();
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerInteract(PlayerInteractEvent event) {
        // 检查玩法是否启用
        if (!configManager.isFireballEnabled()) {
            return;
        }

        // 检查是否右键点击
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        // 检查手中是否是火焰弹
        if (item == null || item.getType() != Material.FIRE_CHARGE) {
            return;
        }

        // 检查冷却
        if (isOnCooldown(player)) {
            // 冷却期间必须取消事件，避免原版火焰弹绕过冷却
            event.setCancelled(true);
            // 是否静默冷却（false 时提示剩余冷却时间）
            if (!configManager.isFireballSilentCooldown()) {
                player.sendMessage(org.bukkit.ChatColor.RED + "火焰弹正在冷却中，请稍后再试！");
            }
            return;
        }

        // 取消原右键事件（可配置）
        if (configManager.isFireballCancelEvent()) {
            event.setCancelled(true);
        }

        // 发射火焰弹
        launchFireball(player);

        // 消耗火焰弹（创造模式且开启无限时不消耗）
        boolean creativeInfinite = configManager.isFireballCreativeInfinite() && player.getGameMode() == GameMode.CREATIVE;
        if (!creativeInfinite) {
            int consume = configManager.getFireballConsumeAmount();
            item.setAmount(Math.max(0, item.getAmount() - consume));
        }

        // 设置冷却
        setCooldown(player);
    }

    private void launchFireball(Player player) {
        // 获取玩家视线方向
        Vector direction = player.getEyeLocation().getDirection();

        // 创建小火焰弹（SmallFireball）
        SmallFireball fireball = player.getWorld().spawn(
                player.getEyeLocation().add(direction.clone().multiply(2)),
                SmallFireball.class
        );

        // 设置发射者、方向、速度
        fireball.setShooter(player);
        fireball.setDirection(direction);
        fireball.setIsIncendiary(true);
        fireball.setMetadata(FIREBALL_META, new FixedMetadataValue(plugin, true));

        // 设置速度
        double speed = configManager.getFireballSpeed();
        fireball.setVelocity(direction.multiply(speed));

        // 播放火焰发射音效
        if (configManager.isFireballPlaySound()) {
            playFireballSound(player);
        }

        // 生成火焰粒子
        if (configManager.isFireballShowParticles()) {
            player.getWorld().spawnParticle(Particle.FLAME,
                    player.getEyeLocation().add(direction.clone().multiply(0.5)),
                    10, 0.1, 0.1, 0.1, 0.02);
        }
    }

    /**
     * 小火焰弹本身没有爆炸伤害，命中时按配置修正伤害
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFireballDamage(EntityDamageByEntityEvent event) {
        if (!configManager.isFireballEnabled()) {
            return;
        }
        if (!event.getDamager().hasMetadata(FIREBALL_META)) {
            return;
        }
        event.setDamage(Math.max(0.0, configManager.getFireballDamage()));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        cooldownMap.remove(event.getPlayer().getUniqueId());
    }

    private void playFireballSound(Player player) {
        // 播放火焰弹发射音效（向所有附近的玩家播放）
        float volume = 1.0f;
        float pitch = 1.0f;

        // 播放音效：烈焰人发射火球的音效
        player.getWorld().playSound(
                player.getLocation(),
                Sound.ENTITY_BLAZE_SHOOT,
                volume,
                pitch
        );

        // 额外播放火焰燃烧音效增加效果
        player.getWorld().playSound(
                player.getLocation(),
                Sound.BLOCK_FIRE_AMBIENT,
                volume * 0.5f,
                pitch * 1.2f
        );

        // 播放玩家自身的音效（只对发射者播放）
        player.playSound(
                player.getLocation(),
                Sound.ENTITY_FIREWORK_ROCKET_LAUNCH,
                volume * 0.8f,
                pitch * 0.8f
        );
    }

    private boolean isOnCooldown(Player player) {
        UUID uuid = player.getUniqueId();
        Long lastUse = cooldownMap.get(uuid);
        if (lastUse == null) {
            return false;
        }

        long currentTime = System.currentTimeMillis();
        int cooldownTicks = configManager.getFireballCooldown();
        long cooldownMillis = cooldownTicks * 50L; // 转换ticks为毫秒

        return (currentTime - lastUse) < cooldownMillis;
    }

    private void setCooldown(Player player) {
        cooldownMap.put(player.getUniqueId(), System.currentTimeMillis());
    }
}
