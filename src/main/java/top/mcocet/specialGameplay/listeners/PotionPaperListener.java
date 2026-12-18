package top.mcocet.specialGameplay.listeners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;
import top.mcocet.specialGameplay.utils.EffectData;
import top.mcocet.specialGameplay.utils.PotionPaperManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 药水纸监听器
 *
 * 负责两种交互：
 * - 合成台：纸张 + 任意药水 -> 药水纸
 * - 铁砧：装备/武器/工具 + 药水纸 -> 附带绑定效果的装备
 *
 * 额外玩法：
 * - 铁砧附加存在可配置失败率，失败时药水纸被消耗但装备不获得效果
 * - 装备损失耐久时存在可配置概率丢失已绑定效果
 */
public class PotionPaperListener implements Listener {

    private final ConfigManager configManager;
    private final PotionPaperManager potionPaperManager;
    private final Random random = new Random();

    // 消息冷却，避免事件频繁触发时刷屏
    private final Map<UUID, Long> messageCooldowns = new ConcurrentHashMap<>();
    private static final long MESSAGE_COOLDOWN_MS = 2000;

    public PotionPaperListener() {
        this.configManager = SpecialGameplay.getInstance().getConfigManager();
        this.potionPaperManager = PotionPaperManager.getInstance();
    }

    /**
     * 合成台动态配方：纸张 + 药水 = 药水纸
     */
    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        if (!configManager.isEffectBindEnabled() || !configManager.isPotionPaperCraftingEnabled()) {
            return;
        }

        CraftingInventory inventory = event.getInventory();
        ItemStack[] matrix = inventory.getMatrix();
        ItemStack paper = null;
        ItemStack potion = null;

        for (ItemStack item : matrix) {
            if (item == null || item.getType().isAir()) {
                continue;
            }

            if (item.getType() == Material.PAPER) {
                // 只允许普通纸张，不能是已经制成的药水纸
                if (potionPaperManager.isPotionPaper(item)) {
                    return;
                }
                if (paper == null) {
                    paper = item;
                } else {
                    return; // 多张纸
                }
            } else if (isPotionMaterial(item.getType())) {
                if (potion == null) {
                    potion = item;
                } else {
                    return; // 多瓶药水
                }
            } else {
                return; // 非法材料
            }
        }

        if (paper == null || potion == null) {
            return;
        }

        List<PotionEffect> effects = extractEffectsFromPotion(potion);
        if (effects == null || effects.isEmpty()) {
            return;
        }

        ItemStack result = potionPaperManager.createPotionPaper(effects);
        if (result != null) {
            inventory.setResult(result);
        }
    }

    /**
     * 铁砧应用：装备 + 药水纸 = 带绑定效果的装备
     * 失败时返回原装备（药水纸被消耗）
     */
    @EventHandler
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        if (!configManager.isEffectBindEnabled() || !configManager.isPotionPaperAnvilEnabled()) {
            return;
        }

        ItemStack first = event.getInventory().getItem(0);
        ItemStack second = event.getInventory().getItem(1);

        if (first == null || second == null || first.getType().isAir() || second.getType().isAir()) {
            return;
        }

        // 第一个槽位必须是可附魔装备/武器/工具
        if (!PotionPaperManager.isEquipment(first)) {
            return;
        }

        // 第二个槽位必须是药水纸
        if (!potionPaperManager.isPotionPaper(second)) {
            return;
        }

        List<PotionEffect> effects = potionPaperManager.getPotionPaperEffects(second);
        if (effects == null || effects.isEmpty()) {
            return;
        }

        // 判定是否附加失败
        double failRate = configManager.getPotionPaperApplyFailRate();
        if (!(event.getView().getPlayer() instanceof Player viewer)) {
            return;
        }
        if (random.nextDouble() < failRate) {
            // 失败：结果设为原装备（无绑定效果），药水纸在取出结果时被消耗
            event.setResult(first.clone());
            sendThrottledMessage(viewer, Component.text("药水纸附加失败！", NamedTextColor.RED));
            return;
        }

        ItemStack result = first.clone();
        ItemStack bound = EffectData.bindEffects(result, effects);
        if (bound == null) {
            return;
        }

        event.setResult(bound);
        // 经验等级消耗由服务器默认逻辑决定，Paper 1.21+ 不再支持通过 AnvilInventory#setRepairCost 设置
    }

    /**
     * 装备损失耐久时，按配置概率清除绑定效果
     */
    @EventHandler
    public void onItemDamage(PlayerItemDamageEvent event) {
        if (!configManager.isEffectBindEnabled()) {
            return;
        }

        double lossRate = configManager.getPotionPaperDurabilityLossRate();
        if (lossRate <= 0.0) {
            return;
        }

        ItemStack item = event.getItem();
        if (item == null || item.getType().isAir() || event.getDamage() <= 0) {
            return;
        }

        if (!EffectData.hasBoundEffect(item)) {
            return;
        }

        if (random.nextDouble() < lossRate) {
            if (EffectData.clearEffects(item)) {
                Player player = event.getPlayer();
                sendThrottledMessage(player, Component.text("装备上的药水效果已因耐久损耗而消失！", NamedTextColor.RED));
            }
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        messageCooldowns.remove(event.getPlayer().getUniqueId());
    }

    /**
     * 判断材料是否为药水类物品
     */
    private boolean isPotionMaterial(Material material) {
        return material == Material.POTION
                || material == Material.SPLASH_POTION
                || material == Material.LINGERING_POTION;
    }

    /**
     * 从药水物品中提取所有药水效果
     */
    private List<PotionEffect> extractEffectsFromPotion(ItemStack potion) {
        if (!potion.hasItemMeta() || !(potion.getItemMeta() instanceof PotionMeta meta)) {
            return null;
        }

        List<PotionEffect> effects = new ArrayList<>();

        // 基础药水类型自带的效果
        if (meta.getBasePotionType() != null) {
            effects.addAll(meta.getBasePotionType().getPotionEffects());
        }

        // 额外添加的自定义效果
        effects.addAll(meta.getCustomEffects());

        return effects.isEmpty() ? null : effects;
    }

    /**
     * 发送带冷却的消息，防止刷屏
     */
    private void sendThrottledMessage(Player player, Component message) {
        if (player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long last = messageCooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < MESSAGE_COOLDOWN_MS) {
            return;
        }
        messageCooldowns.put(player.getUniqueId(), now);
        player.sendMessage(message);
    }
}
