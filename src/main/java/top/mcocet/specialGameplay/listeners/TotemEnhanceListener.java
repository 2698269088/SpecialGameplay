package top.mcocet.specialGameplay.listeners;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;
import top.mcocet.specialGameplay.utils.SubstituteTotemManager;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 图腾增强玩法（原版不死图腾）
 *
 * - 背包中的图腾也能触发复活
 * - 图腾使用冷却
 * - 右键主手图腾预激活，预激活期间死亡自动复活
 * - 虚空保护（传送回重生点）
 * - 自定义复活后药水效果
 */
public class TotemEnhanceListener implements Listener {

    private final SpecialGameplay plugin;
    private final ConfigManager configManager;
    private final SubstituteTotemManager substituteTotemManager;

    private final Map<UUID, Long> cooldownUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> warmupUntil = new ConcurrentHashMap<>();

    public TotemEnhanceListener() {
        this.plugin = SpecialGameplay.getInstance();
        this.configManager = plugin.getConfigManager();
        this.substituteTotemManager = SubstituteTotemManager.getInstance();
    }

    private boolean isWorldAllowed(Player player) {
        return !configManager.isTotemEnhanceWorldDisabled(player.getWorld().getName());
    }

    private boolean isNormalTotem(ItemStack item) {
        if (item == null || item.getType() != Material.TOTEM_OF_UNDYING) {
            return false;
        }
        return substituteTotemManager == null || !substituteTotemManager.isSubstituteTotem(item);
    }

    private boolean hasUsableSubstituteTotem(Player player) {
        if (substituteTotemManager == null) {
            return false;
        }
        ItemStack main = player.getInventory().getItemInMainHand();
        ItemStack off = player.getInventory().getItemInOffHand();
        return (substituteTotemManager.isSubstituteTotem(main) && substituteTotemManager.hasRemainingUses(main))
                || (substituteTotemManager.isSubstituteTotem(off) && substituteTotemManager.hasRemainingUses(off));
    }

    private boolean hasNormalTotemInHands(Player player) {
        return isNormalTotem(player.getInventory().getItemInMainHand())
                || isNormalTotem(player.getInventory().getItemInOffHand());
    }

    private boolean hasNormalTotemInInventory(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (isNormalTotem(item)) {
                return true;
            }
        }
        return false;
    }

    private boolean isOnCooldown(Player player) {
        int cooldownSeconds = configManager.getTotemCooldownSeconds();
        if (cooldownSeconds <= 0) {
            return false;
        }
        Long until = cooldownUntil.get(player.getUniqueId());
        return until != null && until > System.currentTimeMillis();
    }

    private void setCooldown(Player player) {
        int cooldownSeconds = configManager.getTotemCooldownSeconds();
        if (cooldownSeconds > 0) {
            cooldownUntil.put(player.getUniqueId(), System.currentTimeMillis() + cooldownSeconds * 1000L);
        }
    }

    private boolean isWarmupActive(Player player) {
        Long until = warmupUntil.get(player.getUniqueId());
        if (until == null) {
            return false;
        }
        if (until <= System.currentTimeMillis()) {
            warmupUntil.remove(player.getUniqueId());
            return false;
        }
        return true;
    }

    private boolean canUseFromInventory(Player player) {
        if (!configManager.isTotemRequirePermission()) {
            return true;
        }
        return player.hasPermission("specialgameplay.totem.inventory");
    }

    /**
     * 右键主手普通图腾，消耗它并进入预激活状态
     */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!configManager.isTotemEnhanceEnabled()) {
            return;
        }
        if (!configManager.isTotemWarmupEnabled()) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        if (!isWorldAllowed(player)) {
            return;
        }
        ItemStack mainHand = player.getInventory().getItemInMainHand();
        if (!isNormalTotem(mainHand)) {
            return;
        }
        if (isWarmupActive(player)) {
            player.sendActionBar(ChatColor.YELLOW + "图腾已经处于预激活状态");
            event.setCancelled(true);
            return;
        }
        if (isOnCooldown(player)) {
            player.sendActionBar(ChatColor.RED + "图腾冷却中，无法预激活");
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);
        mainHand.setAmount(mainHand.getAmount() - 1);
        long until = System.currentTimeMillis() + configManager.getTotemWarmupSeconds() * 1000L;
        warmupUntil.put(player.getUniqueId(), until);
        player.playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, 0.8f, 1.4f);
        player.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING,
                player.getLocation().add(0, 1, 0), 40, 0.4, 0.6, 0.4, 0.1);
        player.sendActionBar(ChatColor.GOLD + "图腾已预激活 " + configManager.getTotemWarmupSeconds() + " 秒");
    }

    /**
     * 处理预激活、虚空保护、背包图腾触发
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLethalDamage(EntityDamageEvent event) {
        if (!configManager.isTotemEnhanceEnabled()) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!isWorldAllowed(player)) {
            return;
        }
        if (event.getCause() == EntityDamageEvent.DamageCause.SUICIDE) {
            return;
        }
        if (event.getFinalDamage() < player.getHealth()) {
            return;
        }
        // 手持可用的替死图腾时交给替死图腾模块处理
        if (hasUsableSubstituteTotem(player)) {
            return;
        }

        boolean voidDamage = event.getCause() == EntityDamageEvent.DamageCause.VOID;

        // 1. 预激活图腾
        if (isWarmupActive(player)) {
            warmupUntil.remove(player.getUniqueId());
            setCooldown(player);
            event.setCancelled(true);
            if (player.getHealth() < 1.0) {
                player.setHealth(1.0);
            }
            if (voidDamage && configManager.isTotemProtectFromVoid()) {
                teleportToRespawn(player);
            }
            playTotemEffect(player);
            scheduleCustomEffects(player, true);
            player.sendActionBar(ChatColor.GOLD + "图腾生效，你被救活了！");
            return;
        }

        // 2. 虚空保护
        if (voidDamage && configManager.isTotemProtectFromVoid()) {
            boolean hasHand = hasNormalTotemInHands(player);
            boolean hasInventory = configManager.isTotemRemoveFromInventory()
                    && canUseFromInventory(player) && hasNormalTotemInInventory(player);
            if ((hasHand || hasInventory) && !isOnCooldown(player)) {
                if (!removeNormalTotem(player, configManager.isTotemRemoveFromInventory() && canUseFromInventory(player))) {
                    return;
                }
                setCooldown(player);
                event.setCancelled(true);
                if (player.getHealth() < 1.0) {
                    player.setHealth(1.0);
                }
                teleportToRespawn(player);
                playTotemEffect(player);
                scheduleCustomEffects(player, true);
                player.sendActionBar(ChatColor.GOLD + "图腾将你从虚空中救回！");
            }
            return;
        }

        // 3. 背包中的图腾触发（手中没有图腾时）
        if (configManager.isTotemRemoveFromInventory() && !hasNormalTotemInHands(player)
                && canUseFromInventory(player) && hasNormalTotemInInventory(player)
                && !isOnCooldown(player)) {
            if (!removeNormalTotem(player, true)) {
                return;
            }
            setCooldown(player);
            event.setDamage(0.0);
            if (player.getHealth() < 1.0) {
                player.setHealth(1.0);
            }
            playTotemEffect(player);
            scheduleCustomEffects(player, true);
            player.sendActionBar(ChatColor.GOLD + "背包中的图腾生效，你被救活了！");
        }
    }

    /**
     * 原版手上图腾触发时：处理冷却和自定义效果
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityResurrect(EntityResurrectEvent event) {
        if (!configManager.isTotemEnhanceEnabled()) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!isWorldAllowed(player)) {
            return;
        }
        EquipmentSlot hand = event.getHand() == EquipmentSlot.OFF_HAND ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
        ItemStack usedItem = player.getInventory().getItem(hand);
        if (!isNormalTotem(usedItem)) {
            return;
        }

        if (isOnCooldown(player)) {
            event.setCancelled(true);
            player.sendActionBar(ChatColor.RED + "图腾冷却中，无法触发复活");
            return;
        }

        setCooldown(player);
        // 下一 tick 用配置的效果替换原版图腾默认效果
        scheduleCustomEffects(player, false);
    }

    private void teleportToRespawn(Player player) {
        Location respawn = player.getRespawnLocation();
        if (respawn == null) {
            respawn = player.getWorld().getSpawnLocation();
        }
        Location destination = respawn.clone();
        player.setFallDistance(0f);
        player.teleportAsync(destination);
    }

    private void playTotemEffect(Player player) {
        player.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING,
                player.getLocation(), 100, 0.5, 1.0, 0.5, 0.1);
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, 1.0f, 1.0f);
    }

    private void scheduleCustomEffects(Player player, boolean clearAll) {
        player.getScheduler().runDelayed(plugin, task -> {
            if (player.isOnline()) {
                applyCustomEffects(player, clearAll);
            }
        }, null, 1L);
    }

    private void applyCustomEffects(Player player, boolean clearAll) {
        if (clearAll) {
            for (PotionEffect effect : new ArrayList<>(player.getActivePotionEffects())) {
                player.removePotionEffect(effect.getType());
            }
        } else {
            player.removePotionEffect(PotionEffectType.REGENERATION);
            player.removePotionEffect(PotionEffectType.ABSORPTION);
            player.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
        }

        int regenSeconds = configManager.getTotemEffectRegenerationSeconds();
        if (regenSeconds > 0) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, regenSeconds * 20, 1));
        }
        int absorptionSeconds = configManager.getTotemEffectAbsorptionSeconds();
        if (absorptionSeconds > 0) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, absorptionSeconds * 20, 1));
        }
        int fireResSeconds = configManager.getTotemEffectFireResistanceSeconds();
        if (fireResSeconds > 0) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, fireResSeconds * 20, 0));
        }
    }

    /**
     * 消耗一个普通图腾（优先主手、副手，其次背包）
     */
    private boolean removeNormalTotem(Player player, boolean includeInventory) {
        ItemStack main = player.getInventory().getItemInMainHand();
        if (isNormalTotem(main)) {
            main.setAmount(main.getAmount() - 1);
            return true;
        }
        ItemStack off = player.getInventory().getItemInOffHand();
        if (isNormalTotem(off)) {
            off.setAmount(off.getAmount() - 1);
            return true;
        }
        if (!includeInventory) {
            return false;
        }
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (isNormalTotem(item)) {
                item.setAmount(item.getAmount() - 1);
                return true;
            }
        }
        return false;
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        cooldownUntil.remove(uuid);
        warmupUntil.remove(uuid);
    }
}
