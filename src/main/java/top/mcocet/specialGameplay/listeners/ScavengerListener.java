package top.mcocet.specialGameplay.listeners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.enchantments.Enchantment;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;
import top.mcocet.specialGameplay.utils.PotionPaperManager;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 拆解/提取附魔玩法
 *
 * 在拆解台放入装备后点击确认：
 * - 有一定几率提取出附魔书（可能降级或失败）
 * - 装备可能损坏，损坏时按几率返还合成材料，否则返还无附魔的装备
 */
public class ScavengerListener implements Listener {

    private static final int INPUT_SLOT = 13;
    private static final int CONFIRM_SLOT = 15;

    private final SpecialGameplay plugin;
    private final ConfigManager configManager;
    private final Map<Material, Map<Material, Integer>> ingredientCache = new ConcurrentHashMap<>();

    public ScavengerListener() {
        this.plugin = SpecialGameplay.getInstance();
        this.configManager = plugin.getConfigManager();
    }

    public static class ScavengerHolder implements InventoryHolder {
        private Inventory inventory;

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public void openGui(Player player) {
        if (!configManager.isScavengerEnabled()) {
            player.sendMessage(ChatColor.RED + "拆解台玩法已被禁用！");
            return;
        }
        ScavengerHolder holder = new ScavengerHolder();
        Inventory inventory = Bukkit.createInventory(holder, 27, Component.text("拆解台"));
        holder.setInventory(inventory);
        fillGui(inventory);
        updateConfirmButton(inventory);
        player.openInventory(inventory);
    }

    private void fillGui(Inventory inventory) {
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(" "));
            pane.setItemMeta(meta);
        }
        for (int i = 0; i < 27; i++) {
            if (i == INPUT_SLOT || i == CONFIRM_SLOT) {
                continue;
            }
            inventory.setItem(i, pane.clone());
        }
    }

    private boolean isSalvageable(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        if (configManager.isScavengerBlacklisted(item.getType())) {
            return false;
        }
        return PotionPaperManager.isEquipment(item);
    }

    private void updateConfirmButton(Inventory inventory) {
        ItemStack input = inventory.getItem(INPUT_SLOT);
        boolean valid = isSalvageable(input);
        ItemStack button = new ItemStack(valid ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE);
        ItemMeta meta = button.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(valid ? "点击拆解" : "放入可拆解装备",
                    valid ? NamedTextColor.GREEN : NamedTextColor.RED));
            List<Component> lore = new ArrayList<>();
            if (valid) {
                lore.add(Component.text("装备损坏几率: "
                        + String.format("%.0f%%", getBreakChance(input) * 100), NamedTextColor.GRAY));
                lore.add(Component.text("材料返还几率: "
                        + String.format("%.0f%%", configManager.getScavengerIngredientReturnChance() * 100), NamedTextColor.GRAY));
                lore.add(Component.text("附魔提取失败率: "
                        + String.format("%.0f%%", configManager.getScavengerEnchantFailChanceBase() * 100), NamedTextColor.GRAY));
                if (configManager.getScavengerExpCost() > 0) {
                    lore.add(Component.text("消耗经验等级: " + configManager.getScavengerExpCost(), NamedTextColor.YELLOW));
                }
                lore.add(Component.text("拆解后装备上的附魔会被移除", NamedTextColor.DARK_GRAY));
            } else {
                lore.add(Component.text("把装备拖到中间槽位", NamedTextColor.GRAY));
            }
            meta.lore(lore);
            button.setItemMeta(meta);
        }
        inventory.setItem(CONFIRM_SLOT, button);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof ScavengerHolder holder)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        Inventory top = holder.getInventory();
        if (event.getClickedInventory() != top) {
            // 禁止快捷移位把物品送入拆解台
            if (event.isShiftClick()) {
                event.setCancelled(true);
            }
            return;
        }

        int rawSlot = event.getRawSlot();
        if (rawSlot == INPUT_SLOT) {
            if (event.isShiftClick()) {
                event.setCancelled(true);
                return;
            }
            // 允许正常放入/取出，并在下一 tick 更新按钮
            scheduleUpdate(player, top);
            return;
        }

        event.setCancelled(true);
        if (rawSlot == CONFIRM_SLOT) {
            processSalvage(player, top);
        }
    }

    private void scheduleUpdate(Player player, Inventory inventory) {
        player.getScheduler().run(plugin, task -> {
            if (player.isOnline()
                    && player.getOpenInventory().getTopInventory().getHolder() instanceof ScavengerHolder holder
                    && holder.getInventory() == inventory) {
                updateConfirmButton(inventory);
            }
        }, null);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof ScavengerHolder holder)) {
            return;
        }
        Inventory inventory = holder.getInventory();
        ItemStack input = inventory.getItem(INPUT_SLOT);
        inventory.setItem(INPUT_SLOT, null);
        if (input != null && !input.getType().isAir() && event.getPlayer() instanceof Player player) {
            giveItem(player, input);
        }
    }

    private double getBreakChance(ItemStack item) {
        Map<Enchantment, Integer> enchantments = item.getEnchantments();
        if (enchantments.isEmpty()) {
            return 1.0;
        }
        double chance = configManager.getScavengerItemBreakChanceBase()
                + enchantments.size() * configManager.getScavengerItemBreakChancePerEnchant();
        for (int level : enchantments.values()) {
            chance += level * configManager.getScavengerItemBreakChancePerLevel();
        }
        return Math.max(0.0, Math.min(configManager.getScavengerItemBreakChanceMax(), chance));
    }

    private void processSalvage(Player player, Inventory inventory) {
        ItemStack input = inventory.getItem(INPUT_SLOT);
        if (!configManager.isScavengerEnabled()) {
            player.sendMessage(ChatColor.RED + "拆解台玩法已被禁用！");
            return;
        }
        if (!isSalvageable(input)) {
            player.sendMessage(ChatColor.RED + "请放入可拆解的装备！");
            return;
        }

        int expCost = configManager.getScavengerExpCost();
        boolean creative = player.getGameMode() == GameMode.CREATIVE;
        if (!creative && expCost > 0 && player.getLevel() < expCost) {
            player.sendMessage(ChatColor.RED + "经验等级不足，需要 " + expCost + " 级！");
            return;
        }

        ItemStack working = input.clone();
        working.setAmount(1);
        Map<Enchantment, Integer> enchantments = new LinkedHashMap<>(working.getEnchantments());
        double breakChance = getBreakChance(working);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        boolean broken = random.nextDouble() < breakChance;

        List<ItemStack> outputs = new ArrayList<>();
        StringBuilder resultMessage = new StringBuilder();
        resultMessage.append(ChatColor.YELLOW).append("拆解结果: ");

        if (broken) {
            resultMessage.append(ChatColor.RED).append("装备损坏").append(ChatColor.YELLOW);
            Map<Material, Integer> ingredients = findRecipeIngredients(working.getType());
            if (!ingredients.isEmpty()) {
                List<String> returnedNames = new ArrayList<>();
                for (Map.Entry<Material, Integer> entry : ingredients.entrySet()) {
                    int returned = 0;
                    for (int i = 0; i < entry.getValue(); i++) {
                        if (random.nextDouble() < configManager.getScavengerIngredientReturnChance()) {
                            returned++;
                        }
                    }
                    if (returned > 0) {
                        outputs.add(new ItemStack(entry.getKey(), returned));
                        returnedNames.add(entry.getKey().name() + " x" + returned);
                    }
                }
                if (!returnedNames.isEmpty()) {
                    resultMessage.append("，返还材料: ").append(String.join(", ", returnedNames));
                }
            }
        } else {
            ItemStack returned = working.clone();
            ItemMeta meta = returned.getItemMeta();
            if (meta != null) {
                for (Enchantment enchantment : new ArrayList<>(meta.getEnchants().keySet())) {
                    meta.removeEnchant(enchantment);
                }
                if (meta instanceof Repairable repairable) {
                    repairable.setRepairCost(0);
                }
                returned.setItemMeta(meta);
            }
            outputs.add(returned);
            resultMessage.append(ChatColor.GREEN).append("装备保留并清除了附魔");
        }

        // 提取附魔书
        int extractedBooks = 0;
        int failedEnchants = 0;
        for (Map.Entry<Enchantment, Integer> entry : enchantments.entrySet()) {
            Enchantment enchantment = entry.getKey();
            int level = entry.getValue();
            int maxLevel = Math.max(1, enchantment.getMaxLevel());
            double failChance = configManager.getScavengerEnchantFailChanceBase()
                    + configManager.getScavengerEnchantFailChancePerLevel() * ((double) level / maxLevel);
            failChance = Math.max(0.0, Math.min(configManager.getScavengerEnchantFailChanceMax(), failChance));

            if (random.nextDouble() < failChance) {
                failedEnchants++;
                continue;
            }
            if (random.nextDouble() < configManager.getScavengerEnchantDowngradeChance()) {
                if (level > 1) {
                    outputs.add(createEnchantedBook(enchantment, level - 1));
                    extractedBooks++;
                } else {
                    failedEnchants++;
                }
            } else {
                outputs.add(createEnchantedBook(enchantment, level));
                extractedBooks++;
            }
        }

        if (!enchantments.isEmpty()) {
            resultMessage.append(ChatColor.YELLOW).append("，提取附魔书: ")
                    .append(ChatColor.GREEN).append(extractedBooks)
                    .append(ChatColor.YELLOW).append(" 本");
            if (failedEnchants > 0) {
                resultMessage.append(ChatColor.YELLOW).append("，失败/降级丢失: ")
                        .append(ChatColor.RED).append(failedEnchants).append(ChatColor.YELLOW).append(" 个");
            }
        }

        if (!creative && expCost > 0) {
            player.setLevel(Math.max(0, player.getLevel() - expCost));
        }

        // 消耗一个输入物品
        if (input.getAmount() <= 1) {
            inventory.setItem(INPUT_SLOT, null);
        } else {
            input.setAmount(input.getAmount() - 1);
        }

        for (ItemStack output : outputs) {
            giveItem(player, output);
        }
        player.sendMessage(resultMessage.toString());
        updateConfirmButton(inventory);
    }

    private ItemStack createEnchantedBook(Enchantment enchantment, int level) {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        EnchantmentStorageMeta meta = (EnchantmentStorageMeta) book.getItemMeta();
        if (meta != null) {
            meta.addEnchant(enchantment, level, true);
            book.setItemMeta(meta);
        }
        return book;
    }

    private Map<Material, Integer> findRecipeIngredients(Material material) {
        return ingredientCache.computeIfAbsent(material, this::resolveIngredients);
    }

    private Map<Material, Integer> resolveIngredients(Material material) {
        Map<Material, Integer> ingredients = new LinkedHashMap<>();
        Iterator<Recipe> iterator = Bukkit.recipeIterator();
        while (iterator.hasNext()) {
            Recipe recipe = iterator.next();
            ItemStack result = recipe.getResult();
            if (result == null || result.getType() != material) {
                continue;
            }
            Map<Material, Integer> found = new LinkedHashMap<>();
            if (recipe instanceof ShapedRecipe shaped) {
                for (RecipeChoice choice : shaped.getChoiceMap().values()) {
                    addChoiceIngredient(found, choice);
                }
            } else if (recipe instanceof ShapelessRecipe shapeless) {
                for (RecipeChoice choice : shapeless.getChoiceList()) {
                    addChoiceIngredient(found, choice);
                }
            } else {
                continue;
            }
            if (!found.isEmpty()) {
                return found;
            }
        }
        return ingredients;
    }

    private void addChoiceIngredient(Map<Material, Integer> map, RecipeChoice choice) {
        Material mat = null;
        if (choice instanceof RecipeChoice.MaterialChoice materialChoice) {
            if (!materialChoice.getChoices().isEmpty()) {
                mat = materialChoice.getChoices().get(0);
            }
        } else if (choice instanceof RecipeChoice.ExactChoice exactChoice) {
            ItemStack stack = exactChoice.getItemStack();
            if (stack != null) {
                mat = stack.getType();
            }
        }
        if (mat == null || mat.isAir()) {
            return;
        }
        map.merge(mat, 1, Integer::sum);
    }

    private void giveItem(Player player, ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return;
        }
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        for (ItemStack left : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), left);
        }
    }
}
