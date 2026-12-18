package top.mcocet.specialGameplay.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import top.mcocet.specialGameplay.SpecialGameplay;

import java.util.ArrayList;
import java.util.List;

/**
 * 君临天下金苹果管理器（与替死图腾完全分离）
 *
 * 独立管理君临天下金苹果的：
 * - 物品创建与识别
 * - 使用次数限制（使用独立的 emperor_apple.enable-use-limit / max-uses 配置）
 * - 剩余使用次数查询
 *
 * NamespacedKey 与原版 SubstituteTotem 插件保持一致，保证物品数据兼容。
 */
public class EmperorAppleManager {

    private static EmperorAppleManager instance;
    private final SpecialGameplay plugin;
    private final DatabaseManager databaseManager;

    // 用于标识君临天下金苹果的 PersistentDataKey，与原版插件一致
    public static final NamespacedKey EMPEROR_APPLE_KEY = new NamespacedKey("substitutetotem", "emperor_apple");

    // 用于存储物品唯一ID的 PersistentDataKey，与原版插件一致
    public static final NamespacedKey ITEM_ID_KEY = new NamespacedKey("substitutetotem", "item_id");

    private EmperorAppleManager(SpecialGameplay plugin) {
        this.plugin = plugin;
        this.databaseManager = DatabaseManager.getInstance();
    }

    /**
     * 初始化单例
     */
    public static EmperorAppleManager init(SpecialGameplay plugin) {
        if (instance == null) {
            instance = new EmperorAppleManager(plugin);
        }
        return instance;
    }

    /**
     * 获取单例
     */
    public static EmperorAppleManager getInstance() {
        return instance;
    }

    /**
     * 重置单例（插件禁用时调用，避免持有已关闭的数据库连接）
     */
    public static void reset() {
        instance = null;
    }

    /**
     * 创建君临天下金苹果（使用独立配置的最大使用次数）
     */
    public ItemStack createEmperorApple() {
        ItemStack apple = new ItemStack(Material.ENCHANTED_GOLDEN_APPLE);
        ItemMeta meta = apple.getItemMeta();

        // 设置名称（金黄色，与原版青蓝色附魔金苹果区分）
        meta.displayName(Component.text("君临天下金苹果", NamedTextColor.YELLOW)
                .decoration(TextDecoration.BOLD, true));

        // 生成唯一物品ID（首次使用时再懒注册到数据库）
        String itemId = databaseManager.generateItemId(DatabaseManager.ItemType.EMPEROR_APPLE);
        int maxUses = plugin.getConfigManager().getEmperorAppleMaxUses();

        // 设置 Lore 描述
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("老款附魔金苹果", NamedTextColor.GRAY));
        lore.add(Component.text("真正的君临天下", NamedTextColor.GRAY));
        // 是否显示剩余使用次数（独立配置）
        if (plugin.getConfigManager().isEmperorAppleShowRemainingUses()) {
            lore.add(Component.text("剩余使用次数: " + maxUses, NamedTextColor.YELLOW));
        }
        meta.lore(lore);

        // 添加客户端不可见的标识属性
        meta.getPersistentDataContainer().set(EMPEROR_APPLE_KEY, PersistentDataType.BYTE, (byte) 1);

        // 添加物品唯一ID
        meta.getPersistentDataContainer().set(ITEM_ID_KEY, PersistentDataType.STRING, itemId);

        // 添加附魔光效
        meta.addEnchant(Enchantment.PROTECTION, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);

        apple.setItemMeta(meta);
        return apple;
    }

    /**
     * 更新物品 Lore 中的剩余使用次数
     */
    public void updateRemainingUsesLore(ItemStack item, int remaining) {
        if (item == null || !plugin.getConfigManager().isEmperorAppleShowRemainingUses()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        List<Component> lore = meta.hasLore() && meta.lore() != null
                ? new ArrayList<>(meta.lore())
                : new ArrayList<>();
        lore.removeIf(line -> PlainTextComponentSerializer.plainText().serialize(line).startsWith("剩余使用次数:"));
        lore.add(Component.text("剩余使用次数: " + remaining, NamedTextColor.YELLOW));
        meta.lore(lore);
        item.setItemMeta(meta);
    }

    /**
     * 检查物品是否为君临天下金苹果
     */
    public boolean isEmperorApple(ItemStack item) {
        if (item == null || item.getType() != Material.ENCHANTED_GOLDEN_APPLE) {
            return false;
        }

        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(EMPEROR_APPLE_KEY, PersistentDataType.BYTE);
    }

    /**
     * 获取物品的唯一ID
     */
    public String getItemId(ItemStack item) {
        if (item == null) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        return meta.getPersistentDataContainer().get(ITEM_ID_KEY, PersistentDataType.STRING);
    }

    /**
     * 检查物品是否还有使用次数（使用金苹果独立的次数限制配置）
     */
    public boolean hasRemainingUses(ItemStack item) {
        // 如果未启用使用次数限制，返回true（无限使用）
        if (!plugin.getConfigManager().isEmperorAppleUseLimitEnabled()) {
            return true;
        }

        String itemId = getItemId(item);
        if (itemId == null) {
            return false;
        }
        databaseManager.ensureRegistered(itemId, DatabaseManager.ItemType.EMPEROR_APPLE,
                plugin.getConfigManager().getEmperorAppleMaxUses());
        return databaseManager.isValidItem(itemId);
    }

    /**
     * 使用物品（减少使用次数）
     * @return 是否使用成功
     */
    public boolean useItem(ItemStack item) {
        // 如果未启用使用次数限制，直接返回true（无需减少次数）
        if (!plugin.getConfigManager().isEmperorAppleUseLimitEnabled()) {
            return true;
        }

        String itemId = getItemId(item);
        if (itemId == null) {
            return false;
        }
        databaseManager.ensureRegistered(itemId, DatabaseManager.ItemType.EMPEROR_APPLE,
                plugin.getConfigManager().getEmperorAppleMaxUses());
        return databaseManager.useItem(itemId);
    }

    /**
     * 获取物品剩余使用次数
     */
    public int getRemainingUses(ItemStack item) {
        String itemId = getItemId(item);
        if (itemId == null) {
            return 0;
        }
        databaseManager.ensureRegistered(itemId, DatabaseManager.ItemType.EMPEROR_APPLE,
                plugin.getConfigManager().getEmperorAppleMaxUses());
        return databaseManager.getRemainingUses(itemId);
    }
}
