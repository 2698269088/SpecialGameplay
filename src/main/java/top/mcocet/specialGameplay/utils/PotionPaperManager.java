package top.mcocet.specialGameplay.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import top.mcocet.specialGameplay.SpecialGameplay;

import java.util.ArrayList;
import java.util.List;

/**
 * 药水纸管理器
 *
 * 将原版药水与纸张合成，生成可储存药水效果的“药水纸”，
 * 再通过铁砧将药水纸附加到装备/武器/工具上，使其获得 BigEffect 的绑定效果。
 */
public class PotionPaperManager {

    private static PotionPaperManager instance;
    private final SpecialGameplay plugin;

    // 用于标识药水纸的 PersistentDataKey
    public static final NamespacedKey POTION_PAPER_KEY = new NamespacedKey("bigeffect", "potion_paper");
    // 用于存储药水纸上的效果数据
    public static final NamespacedKey POTION_PAPER_EFFECTS_KEY = new NamespacedKey("bigeffect", "potion_paper_effects");

    // 分隔符：效果之间用 ; 分隔，效果属性用 | 分隔（与 EffectData 保持一致）
    private static final String EFFECT_SEPARATOR = ";";
    private static final String PROPERTY_SEPARATOR = "|";

    private PotionPaperManager(SpecialGameplay plugin) {
        this.plugin = plugin;
    }

    /**
     * 初始化单例
     */
    public static PotionPaperManager init(SpecialGameplay plugin) {
        if (instance == null) {
            instance = new PotionPaperManager(plugin);
        }
        return instance;
    }

    /**
     * 获取单例
     */
    public static PotionPaperManager getInstance() {
        return instance;
    }

    /**
     * 创建药水纸
     *
     * @param effects 要储存在药水纸上的药水效果列表
     * @return 药水纸物品，创建失败返回 null
     */
    public ItemStack createPotionPaper(List<PotionEffect> effects) {
        if (effects == null || effects.isEmpty()) {
            return null;
        }

        ItemStack paper = new ItemStack(Material.PAPER);
        ItemMeta meta = paper.getItemMeta();
        if (meta == null) {
            return null;
        }

        // 设置名称
        meta.displayName(Component.text("药水纸", NamedTextColor.LIGHT_PURPLE)
                .decoration(TextDecoration.BOLD, true));

        // 写入持久化数据
        meta.getPersistentDataContainer().set(POTION_PAPER_KEY, PersistentDataType.BYTE, (byte) 1);
        meta.getPersistentDataContainer().set(POTION_PAPER_EFFECTS_KEY, PersistentDataType.STRING, encodeEffects(effects));

        // 设置 Lore
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("蕴含着药水的力量", NamedTextColor.GRAY));
        lore.add(Component.text("在铁砧上与装备结合", NamedTextColor.GRAY));
        lore.add(Component.text("效果:", NamedTextColor.YELLOW));
        for (PotionEffect effect : effects) {
            lore.add(Component.text(
                    "- " + getEffectDisplayName(effect.getType()) + " " + getEffectRomanLevel(effect.getAmplifier())
                            + " (" + (effect.getDuration() / 20.0) + "秒)",
                    NamedTextColor.GREEN));
        }
        meta.lore(lore);

        // 隐藏属性与附魔提示，仅保留附魔光效
        meta.addEnchant(org.bukkit.enchantments.Enchantment.PROTECTION, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);

        paper.setItemMeta(meta);
        return paper;
    }

    /**
     * 判断物品是否为药水纸
     */
    public boolean isPotionPaper(ItemStack item) {
        if (item == null || item.getType() != Material.PAPER || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(POTION_PAPER_KEY, PersistentDataType.BYTE);
    }

    /**
     * 获取药水纸上存储的效果列表
     */
    public List<PotionEffect> getPotionPaperEffects(ItemStack item) {
        if (!isPotionPaper(item)) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        String data = meta.getPersistentDataContainer().get(POTION_PAPER_EFFECTS_KEY, PersistentDataType.STRING);
        return decodeEffects(data);
    }

    /**
     * 判断物品是否为可附加效果的装备/武器/工具
     */
    public static boolean isEquipment(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        String name = item.getType().name();
        return name.endsWith("_HELMET")
                || name.endsWith("_CHESTPLATE")
                || name.endsWith("_LEGGINGS")
                || name.endsWith("_BOOTS")
                || name.endsWith("_SWORD")
                || name.endsWith("_AXE")
                || name.endsWith("_PICKAXE")
                || name.endsWith("_SHOVEL")
                || name.endsWith("_HOE")
                || name.endsWith("_BOW")
                || name.endsWith("_CROSSBOW")
                || name.endsWith("_TRIDENT")
                || name.endsWith("_SHIELD")
                || name.endsWith("_ELYTRA")
                || name.endsWith("_FISHING_ROD")
                || name.endsWith("_SHEARS")
                || name.endsWith("_FLINT_AND_STEEL")
                || name.endsWith("_CARROT_ON_A_STICK")
                || name.endsWith("_WARPED_FUNGUS_ON_A_STICK")
                || name.endsWith("_BRUSH")
                || name.endsWith("_MACE");
    }

    /**
     * 将效果列表编码为字符串
     */
    private String encodeEffects(List<PotionEffect> effects) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < effects.size(); i++) {
            PotionEffect effect = effects.get(i);
            sb.append(effect.getType().getKey().toString())
              .append(PROPERTY_SEPARATOR)
              .append(effect.getDuration())
              .append(PROPERTY_SEPARATOR)
              .append(effect.getAmplifier());
            if (i < effects.size() - 1) {
                sb.append(EFFECT_SEPARATOR);
            }
        }
        return sb.toString();
    }

    /**
     * 将字符串解码为效果列表
     */
    private List<PotionEffect> decodeEffects(String data) {
        if (data == null || data.isEmpty()) {
            return null;
        }
        List<PotionEffect> effects = new ArrayList<>();
        try {
            String[] effectStrings = data.split("\\" + EFFECT_SEPARATOR);
            for (String effectStr : effectStrings) {
                String[] parts = effectStr.split("\\" + PROPERTY_SEPARATOR);
                if (parts.length != 3) {
                    continue;
                }
                PotionEffectType type = PotionEffectType.getByKey(NamespacedKey.fromString(parts[0]));
                int duration = Integer.parseInt(parts[1]);
                int amplifier = Integer.parseInt(parts[2]);
                if (type != null) {
                    effects.add(new PotionEffect(type, duration, amplifier, false, false, true));
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("[PotionPaperManager] 解析药水纸效果失败: " + e.getMessage());
        }
        return effects.isEmpty() ? null : effects;
    }

    /**
     * 获取药水效果的等级（罗马数字）
     */
    private String getEffectRomanLevel(int amplifier) {
        switch (amplifier) {
            case 0: return "I";
            case 1: return "II";
            case 2: return "III";
            case 3: return "IV";
            case 4: return "V";
            default: return String.valueOf(amplifier + 1);
        }
    }

    /**
     * 获取药水效果的显示名称
     */
    private String getEffectDisplayName(PotionEffectType type) {
        if (type == null) return "未知效果";

        String name = type.getKey().getKey();
        switch (name) {
            case "speed": return "速度";
            case "slowness": return "缓慢";
            case "haste": return "急迫";
            case "mining_fatigue": return "挖掘疲劳";
            case "strength": return "力量";
            case "instant_health": return "瞬间治疗";
            case "instant_damage": return "瞬间伤害";
            case "jump_boost": return "跳跃提升";
            case "nausea": return "反胃";
            case "regeneration": return "生命恢复";
            case "resistance": return "抗性提升";
            case "fire_resistance": return "防火";
            case "water_breathing": return "水下呼吸";
            case "invisibility": return "隐身";
            case "blindness": return "失明";
            case "night_vision": return "夜视";
            case "hunger": return "饥饿";
            case "weakness": return "虚弱";
            case "poison": return "中毒";
            case "wither": return "凋零";
            case "health_boost": return "生命提升";
            case "absorption": return "伤害吸收";
            case "saturation": return "饱和";
            case "glowing": return "发光";
            case "levitation": return "漂浮";
            case "luck": return "幸运";
            case "unluck": return "霉运";
            case "slow_falling": return "缓降";
            case "conduit_power": return "潮涌能量";
            case "dolphins_grace": return "海豚的恩惠";
            case "bad_omen": return "不祥之兆";
            case "hero_of_the_village": return "村庄英雄";
            case "darkness": return "黑暗";
            case "trial_omen": return "试炼之兆";
            case "raid_omen": return "袭击之兆";
            case "wind_charged": return "蓄风";
            case "weaving": return "缠绕";
            case "oozing": return "渗浆";
            case "infested": return "寄生";
            default: return name;
        }
    }
}
