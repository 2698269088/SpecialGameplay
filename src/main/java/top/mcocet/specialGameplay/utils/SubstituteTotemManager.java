package top.mcocet.specialGameplay.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import top.mcocet.specialGameplay.SpecialGameplay;

import java.util.ArrayList;
import java.util.List;

/**
 * 替死图腾管理器（与君临天下金苹果完全分离）
 *
 * 独立管理替死图腾的：
 * - 物品创建与识别
 * - 合成配方
 * - 使用次数限制（使用独立的 substitute_totem.enable-use-limit / max-uses 配置）
 * - 剩余使用次数查询
 *
 * NamespacedKey 与原版 SubstituteTotem 插件保持一致，保证物品数据兼容。
 */
public class SubstituteTotemManager {

    private static SubstituteTotemManager instance;
    private final SpecialGameplay plugin;
    private final DatabaseManager databaseManager;

    // 用于标识替死图腾的 PersistentDataKey（客户端不可见），与原版插件一致
    public static final NamespacedKey SUBSTITUTE_TOTEM_KEY = new NamespacedKey("substitutetotem", "substitute_totem");

    // 用于标识被替死图腾杀死的玩家（防止连锁触发），与原版插件一致
    public static final NamespacedKey KILLED_BY_SUBSTITUTE_TOTEM_KEY = new NamespacedKey("substitutetotem", "killed_by_substitute_totem");

    // 用于存储物品唯一ID的 PersistentDataKey，与原版插件一致
    public static final NamespacedKey ITEM_ID_KEY = new NamespacedKey("substitutetotem", "item_id");

    // 替死图腾合成配方 Key，与原版插件一致
    private static final NamespacedKey RECIPE_KEY = new NamespacedKey("substitutetotem", "substitute_totem_recipe");

    private SubstituteTotemManager(SpecialGameplay plugin) {
        this.plugin = plugin;
        this.databaseManager = DatabaseManager.getInstance();
    }

    /**
     * 初始化单例
     */
    public static SubstituteTotemManager init(SpecialGameplay plugin) {
        if (instance == null) {
            instance = new SubstituteTotemManager(plugin);
        }
        return instance;
    }

    /**
     * 获取单例
     */
    public static SubstituteTotemManager getInstance() {
        return instance;
    }

    /**
     * 创建替死图腾物品（使用独立配置的最大使用次数）
     */
    public ItemStack createSubstituteTotem() {
        ItemStack totem = new ItemStack(Material.TOTEM_OF_UNDYING);
        ItemMeta meta = totem.getItemMeta();

        // 设置名称
        meta.displayName(Component.text("替死图腾", NamedTextColor.GOLD)
                .decoration(TextDecoration.BOLD, true));

        // 生成唯一物品ID并注册到数据库
        int maxUses = plugin.getConfigManager().getSubstituteTotemMaxUses();
        String itemId = databaseManager.generateItemId(DatabaseManager.ItemType.SUBSTITUTE_TOTEM);
        databaseManager.registerItem(itemId, DatabaseManager.ItemType.SUBSTITUTE_TOTEM, maxUses);

        // 设置 Lore 描述
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("让攻击者代替玩家死亡", NamedTextColor.GRAY));
        // 是否显示剩余使用次数（独立配置）
        if (plugin.getConfigManager().isSubstituteTotemShowRemainingUses()) {
            lore.add(Component.text("剩余使用次数: " + maxUses, NamedTextColor.YELLOW));
        }
        meta.lore(lore);

        // 添加客户端不可见的标识属性
        meta.getPersistentDataContainer().set(SUBSTITUTE_TOTEM_KEY, PersistentDataType.BYTE, (byte) 1);

        // 添加物品唯一ID
        meta.getPersistentDataContainer().set(ITEM_ID_KEY, PersistentDataType.STRING, itemId);

        // 添加附魔以显示附魔光效（配合 HIDE_ENCHANTS 只显示光效不显示文字）
        meta.addEnchant(Enchantment.PROTECTION, 1, true);

        // 设置隐藏属性（隐藏所有属性显示）
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        meta.addItemFlags(ItemFlag.HIDE_DESTROYS);
        meta.addItemFlags(ItemFlag.HIDE_PLACED_ON);
        meta.addItemFlags(ItemFlag.HIDE_DYE);
        meta.addItemFlags(ItemFlag.HIDE_ARMOR_TRIM);

        totem.setItemMeta(meta);
        return totem;
    }

    /**
     * 检查物品是否为替死图腾
     */
    public boolean isSubstituteTotem(ItemStack item) {
        if (item == null || item.getType() != Material.TOTEM_OF_UNDYING) {
            return false;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }

        return meta.getPersistentDataContainer().has(SUBSTITUTE_TOTEM_KEY, PersistentDataType.BYTE);
    }

    /**
     * 注册替死图腾的合成配方（4个下界之星围绕1个不死图腾）
     */
    public void registerRecipe() {
        ShapedRecipe recipe = new ShapedRecipe(RECIPE_KEY, createSubstituteTotem());
        // N = 下界之星 (NETHER_STAR)
        // T = 不死图腾 (TOTEM_OF_UNDYING)
        recipe.shape(
                " N ",
                "NTN",
                " N "
        );

        recipe.setIngredient('N', Material.NETHER_STAR);
        recipe.setIngredient('T', Material.TOTEM_OF_UNDYING);

        plugin.getServer().addRecipe(recipe);
        plugin.getLogger().info("已注册替死图腾合成配方！");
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
     * 检查物品是否还有使用次数（使用替死图腾独立的次数限制配置）
     */
    public boolean hasRemainingUses(ItemStack item) {
        // 如果未启用使用次数限制，返回true（无限使用）
        if (!plugin.getConfigManager().isSubstituteTotemUseLimitEnabled()) {
            return true;
        }

        String itemId = getItemId(item);
        if (itemId == null) {
            return false;
        }
        return databaseManager.isValidItem(itemId);
    }

    /**
     * 使用物品（减少使用次数）
     * @return 是否使用成功
     */
    public boolean useItem(ItemStack item) {
        // 如果未启用使用次数限制，直接返回true（无需减少次数）
        if (!plugin.getConfigManager().isSubstituteTotemUseLimitEnabled()) {
            return true;
        }

        String itemId = getItemId(item);
        if (itemId == null) {
            return false;
        }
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
        return databaseManager.getRemainingUses(itemId);
    }
}
