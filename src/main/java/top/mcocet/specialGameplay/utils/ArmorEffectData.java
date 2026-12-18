package top.mcocet.specialGameplay.utils;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;

/**
 * 护甲药水效果数据管理器
 *
 * 与 EffectData 使用相同的字符串格式，但使用独立的 PDC Key，
 * 仅在玩家穿戴该护甲时生效。
 */
public class ArmorEffectData {

    private static final NamespacedKey EFFECT_KEY = new NamespacedKey("specialgameplay", "armor_effects");

    private static final String EFFECT_SEPARATOR = ";";
    private static final String PROPERTY_SEPARATOR = "|";
    private static final String LORE_PREFIX = "§7§o护甲效果: ";

    public static ItemStack bindEffect(ItemStack item, PotionEffect effect) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        List<PotionEffect> effects = getBoundEffects(item);
        if (effects == null) {
            effects = new ArrayList<>();
        }
        effects.removeIf(e -> e.getType().equals(effect.getType()));
        effects.add(effect);
        return saveEffectsToItem(item, effects);
    }

    public static ItemStack bindEffects(ItemStack item, List<PotionEffect> effects) {
        if (item == null || item.getType().isAir() || effects == null || effects.isEmpty()) {
            return null;
        }
        List<PotionEffect> existing = getBoundEffects(item);
        if (existing == null) {
            existing = new ArrayList<>();
        }
        for (PotionEffect effect : effects) {
            existing.removeIf(e -> e.getType().equals(effect.getType()));
            existing.add(effect);
        }
        return saveEffectsToItem(item, existing);
    }

    private static ItemStack saveEffectsToItem(ItemStack item, List<PotionEffect> effects) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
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
        meta.getPersistentDataContainer().set(EFFECT_KEY, PersistentDataType.STRING, sb.toString());
        updateLore(meta, effects);
        item.setItemMeta(meta);
        return item;
    }

    private static void updateLore(ItemMeta meta, List<PotionEffect> effects) {
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        removeEffectLore(lore);
        if (!effects.isEmpty()) {
            lore.add("");
            for (PotionEffect effect : effects) {
                lore.add(LORE_PREFIX + EffectData.getEffectDisplayName(effect.getType()) + " "
                        + EffectData.getEffectRomanLevel(effect.getAmplifier()));
            }
        }
        meta.setLore(lore.isEmpty() ? null : lore);
    }

    private static void removeEffectLore(List<String> lore) {
        lore.removeIf(line -> line.startsWith(LORE_PREFIX));
        while (!lore.isEmpty() && lore.get(lore.size() - 1).trim().isEmpty()) {
            lore.remove(lore.size() - 1);
        }
    }

    public static List<PotionEffect> getBoundEffects(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.getPersistentDataContainer().has(EFFECT_KEY, PersistentDataType.STRING)) {
            return null;
        }
        String data = meta.getPersistentDataContainer().get(EFFECT_KEY, PersistentDataType.STRING);
        if (data == null || data.isEmpty()) {
            return null;
        }
        List<PotionEffect> effects = new ArrayList<>();
        try {
            for (String effectStr : data.split("\\" + EFFECT_SEPARATOR)) {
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
        } catch (Exception ignored) {
        }
        return effects.isEmpty() ? null : effects;
    }

    public static boolean hasBoundEffect(ItemStack item) {
        List<PotionEffect> effects = getBoundEffects(item);
        return effects != null && !effects.isEmpty();
    }

    public static boolean clearEffects(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.getPersistentDataContainer().has(EFFECT_KEY, PersistentDataType.STRING)) {
            return false;
        }
        meta.getPersistentDataContainer().remove(EFFECT_KEY);
        if (meta.hasLore()) {
            List<String> lore = new ArrayList<>(meta.getLore());
            removeEffectLore(lore);
            meta.setLore(lore.isEmpty() ? null : lore);
        }
        item.setItemMeta(meta);
        return true;
    }

    /**
     * 判断物品是否为可穿戴护甲
     */
    public static boolean isArmor(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        String name = item.getType().name();
        return name.endsWith("_HELMET")
                || name.endsWith("_CHESTPLATE")
                || name.endsWith("_LEGGINGS")
                || name.endsWith("_BOOTS")
                || item.getType() == Material.TURTLE_HELMET
                || item.getType() == Material.ELYTRA;
    }
}
