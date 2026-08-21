package top.mcocet.specialGameplay.listeners;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;
import top.mcocet.specialGameplay.utils.SubstituteTotemManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 替死图腾监听器
 *
 * 逻辑移植自原版 SubstituteTotem 插件：
 * - 受到致命攻击时，替死图腾触发复活并让攻击者代替玩家死亡
 * - 只对玩家和敌对生物的直接攻击有效
 * - 攻击者持有普通不死图腾时可抵消反噬（可配置）
 * - 创造模式玩家免疫反噬
 * - 支持物品使用次数限制（独立配置 substitute_totem.enable-use-limit / max-uses）
 * - 使用 Folia 区域调度器，兼容 Folia 多线程服务器
 */
public class TotemListener implements Listener {

    private final ConfigManager configManager;
    private final SubstituteTotemManager totemManager;

    // 记录正在触发替死图腾的玩家和对应的攻击者
    // Key: 被攻击的玩家UUID, Value: 攻击者
    private final Map<UUID, LivingEntity> pendingSubstitute = new HashMap<>();

    // 记录正在执行反噬的玩家UUID，防止递归
    private final Map<UUID, Boolean> isExecutingSubstitute = new HashMap<>();

    public TotemListener() {
        this.configManager = SpecialGameplay.getInstance().getConfigManager();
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
            Entity damager = damageByEntityEvent.getDamager();

            // 判断攻击者是否是玩家或敌对生物
            LivingEntity attackerToKill = null;

            if (damager instanceof Player attackerPlayer) {
                attackerToKill = attackerPlayer;
            } else if (damager instanceof Monster attackerMonster && configManager.isTotemRetaliateMonsters()) {
                // 是否启用怪物反噬（可配置）
                attackerToKill = attackerMonster;
            }

            if (attackerToKill != null) {
                // 记录待处理的替死图腾效果
                // 替死图腾本身就是 TOTEM_OF_UNDYING，原版机制会自动触发复活效果
                pendingSubstitute.put(player.getUniqueId(), attackerToKill);

                // 注意：不要在这里手动消耗图腾！
                // 原版图腾机制会在复活时自动消耗手中的图腾（包括替死图腾）
            }
            // 如果不是有效攻击者，不处理，让玩家正常死亡
        }
        // 如果不是实体伤害（如摔伤、环境伤害等），不处理，让玩家正常死亡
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
     * 在原版图腾触发后，执行替死效果（杀死攻击者）并扣除使用次数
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

        // 检查这个玩家是否有待处理的替死图腾效果
        LivingEntity attacker = pendingSubstitute.remove(playerId);
        if (attacker == null) {
            return;
        }

        // 原版图腾复活成功（事件没被取消）
        if (!event.isCancelled()) {
            // 使用 Folia 的区域调度器延迟执行，确保原版图腾动画播放完毕
            // 延迟时间可通过配置调整（retaliation-delay）
            SpecialGameplay.getInstance().getServer().getRegionScheduler().runDelayed(
                    SpecialGameplay.getInstance(), player.getLocation(),
                    task -> {
                        // 检查攻击者是否还存活
                        if (attacker.isDead() || !attacker.isValid()) {
                            return;
                        }

                        // 检查攻击者是否为创造模式玩家，创造模式玩家免疫反噬
                        if (attacker instanceof Player attackerPlayer && attackerPlayer.getGameMode() == GameMode.CREATIVE) {
                            return; // 跳过死亡处理
                        }

                        // 检查是否启用了攻击者普通不死图腾保护功能
                        // 且攻击者是否持有普通不死图腾（不是替死图腾）
                        if (configManager.isAttackerTotemProtectionEnabled() && hasNormalTotem(attacker)) {
                            // 攻击者触发普通图腾复活，避免死亡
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
                    }, configManager.getTotemRetaliationDelay());

            // 使用替死图腾（减少使用次数）
            ItemStack totemToUse = totemManager.isSubstituteTotem(player.getInventory().getItemInMainHand())
                    ? player.getInventory().getItemInMainHand()
                    : player.getInventory().getItemInOffHand();
            totemManager.useItem(totemToUse);
        }
        // 如果复活被取消（比如没有图腾），则替死效果也不触发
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

}
