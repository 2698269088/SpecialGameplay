package top.mcocet.specialGameplay.listeners;

import org.bukkit.ChatColor;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;
import top.mcocet.specialGameplay.utils.EmperorAppleManager;

/**
 * 君临天下金苹果监听器（与替死图腾完全分离）
 *
 * 监听玩家食用君临天下金苹果事件，给予特殊效果：
 * - 生命恢复V（30秒）、抗性提升IV（3分钟）、抗火（5分钟）、伤害吸收IV（2分钟）
 * - 使用金苹果独立的使用次数限制（emperor_apple.enable-use-limit）
 * - 事件在玩家所在线程执行，兼容 Folia 多线程服务器
 */
public class EmperorAppleListener implements Listener {

    private final ConfigManager configManager;
    private final EmperorAppleManager appleManager;

    public EmperorAppleListener() {
        this.configManager = SpecialGameplay.getInstance().getConfigManager();
        this.appleManager = EmperorAppleManager.getInstance();
    }

    /**
     * 监听玩家食用物品事件
     * 如果食用的是君临天下金苹果，给予特殊效果
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerItemConsume(PlayerItemConsumeEvent event) {
        // 检查君临天下金苹果玩法是否启用（独立开关）
        if (!configManager.isEmperorAppleEnabled()) {
            return;
        }

        Player player = event.getPlayer();
        ItemStack consumedItem = event.getItem();

        // 检查是否为君临天下金苹果且还有使用次数
        if (!appleManager.isEmperorApple(consumedItem) || !appleManager.hasRemainingUses(consumedItem)) {
            // 如果是标记的金苹果但没有使用次数了，取消食用事件
            if (appleManager.isEmperorApple(consumedItem)) {
                event.setCancelled(true);
                player.sendMessage(ChatColor.RED + "这个君临天下金苹果已经没有使用次数了！");
            }
            return;
        }

        // 使用金苹果（减少使用次数）
        appleManager.useItem(consumedItem);

        // 给予效果：生命恢复V（30秒）、抗性提升IV（3分钟）、抗火（5分钟）、伤害吸收IV（2分钟）
        // Minecraft 中 1 tick = 1/20 秒，所以：
        // 30秒 = 600 ticks
        // 3分钟 = 180秒 = 3600 ticks
        // 5分钟 = 300秒 = 6000 ticks
        // 2分钟 = 120秒 = 2400 ticks

        player.addPotionEffect(new org.bukkit.potion.PotionEffect(
                org.bukkit.potion.PotionEffectType.REGENERATION, 600, 4));      // 生命恢复V，30秒
        player.addPotionEffect(new org.bukkit.potion.PotionEffect(
                org.bukkit.potion.PotionEffectType.RESISTANCE, 3600, 3));       // 抗性提升IV，3分钟
        player.addPotionEffect(new org.bukkit.potion.PotionEffect(
                org.bukkit.potion.PotionEffectType.FIRE_RESISTANCE, 6000, 0));  // 抗火，5分钟
        player.addPotionEffect(new org.bukkit.potion.PotionEffect(
                org.bukkit.potion.PotionEffectType.ABSORPTION, 2400, 3));       // 伤害吸收IV，2分钟

        // 播放音效和粒子效果
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation(), 30, 0.5, 1.0, 0.5, 0.1);
    }

}
