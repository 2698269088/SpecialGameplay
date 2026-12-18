package top.mcocet.specialGameplay.listeners;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.projectiles.ProjectileSource;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;
import top.mcocet.specialGameplay.utils.SubstituteTotemManager;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 替死图腾监听器
 *
 * - 受到致命攻击时，替死图腾触发复活并让攻击者代替玩家死亡
 * - 支持近战与投射物攻击者
 * - 攻击者持有普通不死图腾时可抵消反噬（可配置）
 * - 创造模式玩家免疫反噬
 * - 使用原版复活流程，但按配置保留图腾并扣减剩余使用次数
 * - 使用区域/实体调度器，兼容 Folia 多线程服务器
 */
public class TotemListener implements Listener {

    private final SpecialGameplay plugin;
    private final ConfigManager configManager;
    private final SubstituteTotemManager totemManager;

    // 记录正在触发替死图腾的玩家和对应的攻击者
    // Key: 被攻击的玩家UUID, Value: 攻击者
    private final Map<UUID, LivingEntity> pendingSubstitute = new ConcurrentHashMap<>();

    // 记录正在执行反噬的玩家UUID，防止递归
    private final Map<UUID, Boolean> isExecutingSubstitute = new ConcurrentHashMap<>();

    public TotemListener() {
        this.plugin = SpecialGameplay.getInstance();
        this.configManager = plugin.getConfigManager();
        this.totemManager = SubstituteTotemManager.getInstance();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        // 检查玩法是否启用
        if (!configManager.isSubstituteTotemEnabled()) {
            return;
        }

        // 只处理玩家受到的伤害
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        // 判断伤害后玩家是否会死亡
        double finalDamage = event.getFinalDamage();
        double health = player.getHealth();

        // 如果最终伤害不足以致死，不处理
        if (finalDamage < health) {
            return;
        }

        // 如果这个玩家正在执行反噬（防止递归），不处理
        if (isExecutingSubstitute.getOrDefault(player.getUniqueId(), false)) {
            return;
        }

        // 检查玩家是否持有替死图腾（主手或副手）且还有使用次数
        ItemStack mainHand = player.getInventory().getItemInMainHand();
        ItemStack offHand = player.getInventory().getItemInOffHand();

        boolean hasSubstituteTotemMain = totemManager.isSubstituteTotem(mainHand) && totemManager.hasRemainingUses(mainHand);
        boolean hasSubstituteTotemOff = totemManager.isSubstituteTotem(offHand) && totemManager.hasRemainingUses(offHand);

        // 如果没有可用的替死图腾，不处理（让原版图腾或正常死亡流程处理）
        if (!hasSubstituteTotemMain && !hasSubstituteTotemOff) {
            return;
        }

        // 判断伤害类型 - 只有实体攻击才有效
        if (event instanceof EntityDamageByEntityEvent damageByEntityEvent) {
            LivingEntity attackerToKill = resolveAttacker(damageByEntityEvent.getDamager());
            if (attackerToKill != null && !attackerToKill.getUniqueId().equals(player.getUniqueId())) {
                pendingSubstitute.put(player.getUniqueId(), attackerToKill);
            }
        }
    }

    /**
     * 解析攻击者：支持近战与投射物（箭、三叉戟、雪球等）
     */
    private LivingEntity resolveAttacker(Entity damager) {
        Entity source = damager;
        if (source instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Entity shooterEntity) {
                source = shooterEntity;
            } else {
                return null;
            }
        }

        if (source instanceof Player attackerPlayer) {
            return attackerPlayer;
        }
        if (source instanceof Monster attackerMonster && configManager.isTotemRetaliateMonsters()) {
            return attackerMonster;
        }
        return null;
    }

    /**
     * 检查物品是否为普通不死图腾（不是替死图腾）
     */
    private boolean isNormalTotem(ItemStack item) {
        if (item == null || item.getType() != Material.TOTEM_OF_UNDYING) {
            return false;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return true; // 没有meta的图腾视为普通图腾
        }

        // 如果没有替死图腾的标记，就是普通图腾
        return !meta.getPersistentDataContainer().has(SubstituteTotemManager.SUBSTITUTE_TOTEM_KEY, PersistentDataType.BYTE);
    }

    /**
     * 检查实体是否持有普通不死图腾（主手或副手）
     */
    private boolean hasNormalTotem(LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return false;
        }

        return isNormalTotem(player.getInventory().getItemInMainHand())
                || isNormalTotem(player.getInventory().getItemInOffHand());
    }

    /**
     * 监听原版图腾复活事件
     * 在原版图腾触发后，执行替死效果（杀死攻击者）、扣除使用次数，
     * 并在需要时把被原版消耗的图腾还回玩家手中。
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onEntityResurrect(EntityResurrectEvent event) {
        // 检查玩法是否启用
        if (!configManager.isSubstituteTotemEnabled()) {
            return;
        }

        // 只处理玩家
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        UUID playerId = player.getUniqueId();

        // 取出待处理的攻击者（环境伤害等没有攻击者）
        LivingEntity attacker = pendingSubstitute.remove(playerId);

        if (event.isCancelled()) {
            return;
        }

        // 确定原版实际消耗的那只手
        EquipmentSlot usedSlot = event.getHand() == EquipmentSlot.OFF_HAND ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
        ItemStack totem = player.getInventory().getItem(usedSlot);

        // 如果原版使用的手并不是可用的替死图腾（例如双持时用的是普通图腾），不触发替死
        if (!totemManager.isSubstituteTotem(totem) || !totemManager.hasRemainingUses(totem)) {
            return;
        }

        // 在物品被原版消耗前保存一份副本
        ItemStack savedTotem = totem.clone();

        // 扣除使用次数
        totemManager.useItem(totem);

        boolean useLimit = configManager.isSubstituteTotemUseLimitEnabled();
        boolean keepTotem;
        if (useLimit) {
            int remaining = totemManager.getRemainingUses(totem);
            keepTotem = remaining > 0;
            totemManager.updateRemainingUsesLore(savedTotem, remaining);
        } else {
            keepTotem = true;
        }

        // 原版会在事件返回后消耗图腾；下一 tick 需要时再补回
        if (keepTotem) {
            final EquipmentSlot restoreSlot = usedSlot;
            player.getScheduler().runDelayed(plugin, task -> restoreTotem(player, restoreSlot, savedTotem), null, 1L);
        }

        // 延迟执行反噬，在攻击者自己的区域/实体线程上操作
        if (attacker != null) {
            long delay = Math.max(1L, configManager.getTotemRetaliationDelay());
            attacker.getScheduler().runDelayed(plugin, task -> retaliate(attacker), null, delay);
        }
    }

    /**
     * 恢复被原版消耗掉的替死图腾
     */
    private void restoreTotem(Player player, EquipmentSlot slot, ItemStack savedTotem) {
        if (!player.isOnline() || savedTotem == null) {
            return;
        }
        ItemStack current = player.getInventory().getItem(slot);
        if (current != null && totemManager.isSubstituteTotem(current)
                && savedTotem.getItemMeta() != null && current.getItemMeta() != null
                && java.util.Objects.equals(totemManager.getItemId(current), totemManager.getItemId(savedTotem))) {
            // 图腾没有被原版消耗（其他插件可能取消了消耗）
            return;
        }
        if (current == null || current.getType().isAir()) {
            player.getInventory().setItem(slot, savedTotem);
        } else if (player.getInventory().addItem(savedTotem).isEmpty()) {
            // 已放入背包
        } else {
            player.getWorld().dropItemNaturally(player.getLocation(), savedTotem);
        }
    }

    /**
     * 反噬攻击者（在攻击者所属线程执行）
     */
    private void retaliate(LivingEntity attacker) {
        if (attacker == null || attacker.isDead() || !attacker.isValid()) {
            return;
        }

        // 检查攻击者是否为创造模式玩家，创造模式玩家免疫反噬
        if (attacker instanceof Player attackerPlayer && attackerPlayer.getGameMode() == GameMode.CREATIVE) {
            return;
        }

        // 检查是否启用了攻击者普通不死图腾保护功能
        // 且攻击者是否持有普通不死图腾（不是替死图腾）
        if (configManager.isAttackerTotemProtectionEnabled() && hasNormalTotem(attacker)) {
            if (attacker instanceof Player attackerPlayer) {
                // 消耗一个普通图腾（优先主手，其次副手）
                ItemStack mainHand = attackerPlayer.getInventory().getItemInMainHand();
                ItemStack offHand = attackerPlayer.getInventory().getItemInOffHand();

                if (isNormalTotem(mainHand)) {
                    mainHand.setAmount(mainHand.getAmount() - 1);
                } else if (isNormalTotem(offHand)) {
                    offHand.setAmount(offHand.getAmount() - 1);
                }

                // 播放原版图腾复活效果
                attackerPlayer.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING,
                        attackerPlayer.getLocation(), 100, 0.5, 1.0, 0.5, 0.1);
                attackerPlayer.getWorld().playSound(attackerPlayer.getLocation(),
                        Sound.ITEM_TOTEM_USE, 1.0f, 1.0f);

                // 给予攻击者原版复活效果
                attackerPlayer.addPotionEffect(new org.bukkit.potion.PotionEffect(
                        org.bukkit.potion.PotionEffectType.REGENERATION, 900, 1));
                attackerPlayer.addPotionEffect(new org.bukkit.potion.PotionEffect(
                        org.bukkit.potion.PotionEffectType.ABSORPTION, 100, 1));
                attackerPlayer.addPotionEffect(new org.bukkit.potion.PotionEffect(
                        org.bukkit.potion.PotionEffectType.FIRE_RESISTANCE, 800, 0));

                // 设置攻击者生命值（原版图腾复活后设为1）
                attackerPlayer.setHealth(1.0);
            }
            return; // 攻击者被救了，不执行死亡
        }

        // 标记攻击者正在执行反噬（防止递归）
        UUID attackerId = null;
        if (attacker instanceof Player attackerPlayer) {
            attackerId = attackerPlayer.getUniqueId();
            isExecutingSubstitute.put(attackerId, true);
        }

        // 杀死攻击者
        attacker.setHealth(0.0);

        // 清除攻击者的反噬执行标记
        if (attackerId != null) {
            isExecutingSubstitute.remove(attackerId);
        }
    }

    /**
     * 合成时替换为拥有独立物品ID的替死图腾
     */
    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        if (!configManager.isSubstituteTotemEnabled() || !configManager.isSubstituteTotemCraftingEnabled()) {
            return;
        }
        if (SubstituteTotemManager.isSubstituteTotemRecipe(event.getRecipe())) {
            event.getInventory().setResult(totemManager.createSubstituteTotem());
        }
    }

    /**
     * 玩家重生时清理可能残留的待处理记录
     */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        // 清理可能残留的待处理记录
        pendingSubstitute.remove(playerId);
        // 清理反噬执行标记
        isExecutingSubstitute.remove(playerId);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        pendingSubstitute.remove(playerId);
        isExecutingSubstitute.remove(playerId);
    }
}
