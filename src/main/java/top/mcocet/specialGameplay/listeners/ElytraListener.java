package top.mcocet.specialGameplay.listeners;

import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 鞘翅弹射与推进玩法
 *
 * - 弹射：穿戴鞘翅、站在地面蹲下并右键开始蓄力，蓄力完成后松开蹲下向上弹射
 * - 推进：滑翔时右键触发加速，按住潜行时为超级推进；支持经验或物品消耗、速度上限
 */
public class ElytraListener implements Listener {

    private final SpecialGameplay plugin;
    private final ConfigManager configManager;

    // 玩家开始蓄力的时间
    private final Map<UUID, Long> chargeStart = new ConcurrentHashMap<>();
    // 速度显示 actionbar 上次发送时间
    private final Map<UUID, Long> lastSpeedActionbar = new ConcurrentHashMap<>();

    public ElytraListener() {
        this.plugin = SpecialGameplay.getInstance();
        this.configManager = plugin.getConfigManager();
    }

    private boolean isWearingElytra(Player player) {
        ItemStack chestplate = player.getInventory().getChestplate();
        return chestplate != null && chestplate.getType() == Material.ELYTRA;
    }

    private boolean matchesItem(Player player, Material required) {
        if (required == null || required == Material.AIR) {
            return true;
        }
        return player.getInventory().getItemInMainHand().getType() == required
                || player.getInventory().getItemInOffHand().getType() == required;
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!configManager.isElytraEnabled()) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        if (!isWearingElytra(player)) {
            return;
        }

        if (player.isGliding()) {
            handleBoost(event, player);
        } else {
            handleLaunchCharge(event, player);
        }
    }

    private void handleLaunchCharge(PlayerInteractEvent event, Player player) {
        if (!configManager.isElytraLaunchEnabled()) {
            return;
        }
        if (!player.isSneaking() || !player.isOnGround()) {
            return;
        }
        if (!player.hasPermission("specialgameplay.elytra.launch")) {
            return;
        }
        if (!matchesItem(player, configManager.getElytraLaunchItem())) {
            return;
        }

        event.setCancelled(true);
        long now = System.currentTimeMillis();
        Long start = chargeStart.get(player.getUniqueId());
        if (start == null) {
            chargeStart.put(player.getUniqueId(), now);
            if (configManager.getElytraLaunchChargeMs() <= 0) {
                player.sendActionBar(ChatColor.AQUA + "蓄力完成，松开蹲下弹射");
            } else {
                player.sendActionBar(ChatColor.AQUA + "蓄力中... 0%");
            }
            return;
        }

        long elapsed = now - start;
        int chargeMs = configManager.getElytraLaunchChargeMs();
        if (elapsed >= chargeMs) {
            player.sendActionBar(ChatColor.GREEN + "蓄力完成，松开蹲下弹射");
        } else {
            int percent = chargeMs <= 0 ? 100 : (int) Math.min(100, elapsed * 100 / chargeMs);
            player.sendActionBar(ChatColor.AQUA + "蓄力中... " + percent + "%");
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onToggleSneak(PlayerToggleSneakEvent event) {
        if (!configManager.isElytraEnabled() || event.isSneaking()) {
            return;
        }
        Player player = event.getPlayer();
        Long start = chargeStart.remove(player.getUniqueId());
        if (start == null) {
            return;
        }
        if (!configManager.isElytraLaunchEnabled() || !isWearingElytra(player)
                || !player.hasPermission("specialgameplay.elytra.launch")) {
            return;
        }
        long elapsed = System.currentTimeMillis() - start;
        if (elapsed < configManager.getElytraLaunchChargeMs()) {
            player.sendActionBar(ChatColor.RED + "蓄力不足，弹射取消");
            return;
        }

        player.setVelocity(new Vector(0, configManager.getElytraLaunchPower(), 0));
        player.setFallDistance(0f);
        player.setRotation(player.getLocation().getYaw(), 90f);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.0f, 1.0f);
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 30, 0.4, 0.1, 0.4, 0.05);
        player.sendActionBar(ChatColor.GREEN + "弹射起飞！");

        // 下一 tick 自动展开鞘翅
        player.getScheduler().runDelayed(plugin, task -> {
            if (player.isOnline() && player.isGliding() == false && isWearingElytra(player)
                    && !player.isOnGround()) {
                player.setGliding(true);
            }
        }, null, 1L);
    }

    private void handleBoost(PlayerInteractEvent event, Player player) {
        if (!configManager.isElytraBoostEnabled()) {
            return;
        }
        if (!player.hasPermission("specialgameplay.elytra.boost")) {
            return;
        }
        Material required = configManager.getElytraBoostItem();
        if (!matchesItem(player, required)) {
            return;
        }

        event.setCancelled(true);

        Vector velocity = player.getVelocity();
        double speed = velocity.length();
        double maxSpeed = configManager.getElytraMaxSpeed();
        if (speed >= maxSpeed) {
            player.sendActionBar(ChatColor.RED + "当前速度已达上限");
            return;
        }

        boolean creative = player.getGameMode() == GameMode.CREATIVE;
        int expCost = configManager.getElytraBoostExpCost();
        if (!creative && expCost > 0) {
            if (player.getLevel() < expCost) {
                player.sendActionBar(ChatColor.RED + "经验不足，需要 " + expCost + " 级");
                return;
            }
        }

        // 计算实际消耗
        boolean consumeItem = configManager.isElytraConsumeItem() && required != null && required != Material.AIR;
        if (!creative) {
            if (expCost > 0) {
                player.setLevel(Math.max(0, player.getLevel() - expCost));
            }
            if (consumeItem) {
                consumeBoostItem(player, required);
            }
        }

        double multiplier = player.isSneaking()
                ? configManager.getElytraSuperBoostMultiplier()
                : configManager.getElytraBoostMultiplier();
        Vector direction = speed > 0.01
                ? velocity.clone().normalize()
                : player.getEyeLocation().getDirection().normalize();
        double newSpeed = Math.min(maxSpeed, Math.max(speed, 0.5) * multiplier);
        player.setVelocity(direction.multiply(newSpeed));

        Sound sound = player.isSneaking() ? Sound.ENTITY_GENERIC_EXPLODE : Sound.ENTITY_FIREWORK_ROCKET_LAUNCH;
        player.getWorld().playSound(player.getLocation(), sound, 1.0f, 1.2f);
        player.getWorld().spawnParticle(
                player.isSneaking() ? Particle.FLAME : Particle.CLOUD,
                player.getLocation(), 20, 0.3, 0.3, 0.3, 0.02);
    }

    private void consumeBoostItem(Player player, Material material) {
        ItemStack main = player.getInventory().getItemInMainHand();
        if (main.getType() == material) {
            main.setAmount(main.getAmount() - 1);
            return;
        }
        ItemStack off = player.getInventory().getItemInOffHand();
        if (off.getType() == material) {
            off.setAmount(off.getAmount() - 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!configManager.isElytraEnabled() || !configManager.isElytraShowSpeedActionbar()) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.isGliding()) {
            return;
        }
        long now = System.currentTimeMillis();
        long intervalMs = configManager.getElytraSpeedActionbarIntervalTicks() * 50L;
        Long last = lastSpeedActionbar.get(player.getUniqueId());
        if (last != null && now - last < intervalMs) {
            return;
        }
        lastSpeedActionbar.put(player.getUniqueId(), now);
        double blocksPerSecond = player.getVelocity().length() * 20.0;
        player.sendActionBar(ChatColor.AQUA + String.format("速度: %.2f 格/秒", blocksPerSecond));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        chargeStart.remove(uuid);
        lastSpeedActionbar.remove(uuid);
    }
}
