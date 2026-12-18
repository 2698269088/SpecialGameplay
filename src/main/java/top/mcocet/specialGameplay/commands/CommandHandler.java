package top.mcocet.specialGameplay.commands;

import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;
import top.mcocet.specialGameplay.listeners.ArmorEffectListener;
import top.mcocet.specialGameplay.listeners.EffectListener;
import top.mcocet.specialGameplay.listeners.LoveListener;
import top.mcocet.specialGameplay.listeners.SleepSpeedupListener;
import top.mcocet.specialGameplay.utils.ArmorEffectData;
import top.mcocet.specialGameplay.utils.EffectData;
import top.mcocet.specialGameplay.utils.EmperorAppleManager;
import top.mcocet.specialGameplay.utils.PlayerHeadManager;
import top.mcocet.specialGameplay.utils.PotionPaperManager;
import top.mcocet.specialGameplay.utils.SubstituteTotemManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 插件统一命令处理器（/specialgameplay）
 *
 * 所有玩法命令均合并到本类统一处理：
 * - reload / status / toggle            管理命令（权限 specialgameplay.admin）
 * - st                                  获取替死图腾（权限 substitutetotem.get）
 * - gap                                 获取君临天下金苹果（权限 emperorapple.get）
 * - bindEffect <效果> [等级]            为手持物品绑定药水效果（权限 bigeffect.bind）
 * - bindEffect clear / bindEffect list  清除 / 查看绑定效果
 */
public class CommandHandler implements CommandExecutor, TabCompleter {

    private final SpecialGameplay plugin;
    private final ConfigManager configManager;

    // 所有玩法名称（toggle / status 使用）
    private static final List<String> FEATURES = Arrays.asList(
            "fireball", "ride", "substitute_totem", "emperor_apple", "effect_bind", "love", "head",
            "elevator", "armor_effects", "elytra", "sleep_speedup", "totem_enhance", "scavenger", "sit");

    // 效果绑定子命令
    private static final List<String> BIND_SUBCOMMANDS = Arrays.asList("clear", "list");

    // 等级建议（bindEffect 补全使用）
    private static final List<String> LEVEL_SUGGESTIONS = Arrays.asList("1", "2", "3", "4", "5");

    // 所有可用的药水效果名称列表（bindEffect 补全使用）
    private static final List<String> ALL_EFFECTS = Arrays.stream(PotionEffectType.values())
            .map(type -> type.getKey().getKey())
            .collect(Collectors.toList());

    public CommandHandler(SpecialGameplay plugin) {
        this.plugin = plugin;
        this.configManager = plugin.getConfigManager();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // 无参数时显示帮助
        if (args.length == 0) {
            sendHelpMessage(sender);
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "reload":
                return handleReload(sender);
            case "status":
                return handleStatus(sender);
            case "toggle":
                return handleToggle(sender, args);
            case "st":
            case "totem":
                return handleSubstituteTotem(sender);
            case "gap":
            case "apple":
                return handleEmperorApple(sender);
            case "bind":
            case "bindeffect":
                return handleBindEffect(sender, args);
            case "potionpaper":
            case "pp":
                return handlePotionPaper(sender, args);
            case "armoreffect":
            case "armoreffects":
                return handleArmorEffect(sender, args);
            case "scavenge":
            case "scavenger":
                return handleScavenge(sender);
            case "head":
                return handleHead(sender, args);
            default:
                sender.sendMessage(ChatColor.RED + "未知命令！使用 /" + label + " 查看帮助");
                return true;
        }
    }


    private boolean handleReload(CommandSender sender) {
        if (!sender.hasPermission("specialgameplay.reload")) {
            sender.sendMessage(ChatColor.RED + "你没有权限使用此命令！");
            return true;
        }
        try {
            configManager.reloadConfig();
            plugin.syncSubstituteTotemRecipe();
            sender.sendMessage(ChatColor.GREEN + "✓ 配置文件已重新加载！");

            // 根据新配置启停效果绑定任务
            EffectListener effectListener = plugin.getEffectListener();
            if (effectListener != null) {
                if (configManager.isEffectBindEnabled()) {
                    effectListener.startTasksForExistingPlayers();
                } else {
                    effectListener.stopAllTasks();
                }
            }

            // 根据新配置启停贴贴玩法任务
            LoveListener loveListener = plugin.getLoveListener();
            if (loveListener != null) {
                if (configManager.isLoveEnabled()) {
                    loveListener.startTasks();
                } else {
                    loveListener.stopTasks();
                }
            }

            // 根据新配置启停护甲效果任务
            ArmorEffectListener armorEffectListener = plugin.getArmorEffectListener();
            if (armorEffectListener != null) {
                if (configManager.isArmorEffectsEnabled()) {
                    armorEffectListener.startTasks();
                } else {
                    armorEffectListener.stopAllTasks();
                }
            }

            // 根据新配置启停睡觉加速任务
            SleepSpeedupListener sleepSpeedupListener = plugin.getSleepSpeedupListener();
            if (sleepSpeedupListener != null) {
                if (configManager.isSleepSpeedupEnabled()) {
                    sleepSpeedupListener.startTasks();
                } else {
                    sleepSpeedupListener.stopAllTasks();
                }
            }

            // 显示所有玩法当前状态
            sender.sendMessage(ChatColor.AQUA + "当前玩法状态:");
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 火焰弹玩法: " +
                    (configManager.isFireballEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 骑乘玩法: " +
                    (configManager.isRideEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 替死图腾玩法: " +
                    (configManager.isSubstituteTotemEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 君临天下金苹果玩法: " +
                    (configManager.isEmperorAppleEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 效果绑定玩法: " +
                    (configManager.isEffectBindEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 药水纸玩法: " +
                    ((configManager.isPotionPaperCraftingEnabled() || configManager.isPotionPaperAnvilEnabled())
                            ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 贴贴玩法: " +
                    (configManager.isLoveEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 头颅获取玩法: " +
                    (configManager.isHeadEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 电梯告示牌玩法: " +
                    (configManager.isElevatorEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 护甲药水效果玩法: " +
                    (configManager.isArmorEffectsEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 鞘翅玩法: " +
                    (configManager.isElytraEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 睡觉加速玩法: " +
                    (configManager.isSleepSpeedupEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 图腾增强玩法: " +
                    (configManager.isTotemEnhanceEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 拆解台玩法: " +
                    (configManager.isScavengerEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  ▶ 坐下玩法: " +
                    (configManager.isSitEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            return true;
        } catch (Exception e) {
            sender.sendMessage(ChatColor.RED + "✗ 配置文件加载失败！请检查配置文件格式是否正确。");
            plugin.getLogger().severe("配置文件加载失败: " + e.getMessage());
            return true;
        }
    }

    private boolean handleToggle(CommandSender sender, String[] args) {
        if (!sender.hasPermission("specialgameplay.toggle")) {
            sender.sendMessage(ChatColor.RED + "你没有权限使用此命令！");
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "用法: /specialgameplay toggle <玩法名>");
            sender.sendMessage(ChatColor.YELLOW + "可用玩法: " + String.join(", ", FEATURES));
            return true;
        }

        String feature = args[1].toLowerCase();

        if (feature.equals("fireball")) {
            boolean current = configManager.isFireballEnabled();
            boolean newState = !current;
            plugin.getConfig().set("gameplay.fireball.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            sender.sendMessage(ChatColor.GREEN + "✓ 火焰弹玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("ride")) {
            boolean current = configManager.isRideEnabled();
            boolean newState = !current;
            plugin.getConfig().set("gameplay.ride.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            sender.sendMessage(ChatColor.GREEN + "✓ 骑乘玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("substitute_totem")) {
            boolean current = configManager.isSubstituteTotemEnabled();
            boolean newState = !current;
            plugin.getConfig().set("gameplay.substitute_totem.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            plugin.syncSubstituteTotemRecipe();
            sender.sendMessage(ChatColor.GREEN + "✓ 替死图腾玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("effect_bind")) {
            boolean current = configManager.isEffectBindEnabled();
            boolean newState = !current;
            plugin.getConfig().set("gameplay.effect_bind.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            EffectListener effectListener = plugin.getEffectListener();
            if (effectListener != null) {
                if (newState) {
                    effectListener.startTasksForExistingPlayers();
                } else {
                    effectListener.stopAllTasks();
                }
            }
            sender.sendMessage(ChatColor.GREEN + "✓ 效果绑定玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("emperor_apple")) {
            boolean current = configManager.isEmperorAppleEnabled();
            boolean newState = !current;
            plugin.getConfig().set("gameplay.emperor_apple.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            sender.sendMessage(ChatColor.GREEN + "✓ 君临天下金苹果玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("love")) {
            boolean current = configManager.isLoveEnabled();
            boolean newState = !current;
            plugin.getConfig().set("gameplay.love.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            LoveListener loveListener = plugin.getLoveListener();
            if (loveListener != null) {
                if (newState) {
                    loveListener.startTasks();
                } else {
                    loveListener.stopTasks();
                }
            }
            sender.sendMessage(ChatColor.GREEN + "✓ 贴贴玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("head")) {
            boolean current = configManager.isHeadEnabled();
            boolean newState = !current;
            plugin.getConfig().set("gameplay.head.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            sender.sendMessage(ChatColor.GREEN + "✓ 头颅获取玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("elevator")) {
            boolean newState = !configManager.isElevatorEnabled();
            plugin.getConfig().set("gameplay.elevator.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            sender.sendMessage(ChatColor.GREEN + "✓ 电梯告示牌玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("armor_effects")) {
            boolean newState = !configManager.isArmorEffectsEnabled();
            plugin.getConfig().set("gameplay.armor_effects.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            ArmorEffectListener armorEffectListener = plugin.getArmorEffectListener();
            if (armorEffectListener != null) {
                if (newState) {
                    armorEffectListener.startTasks();
                } else {
                    armorEffectListener.stopAllTasks();
                }
            }
            sender.sendMessage(ChatColor.GREEN + "✓ 护甲药水效果玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("elytra")) {
            boolean newState = !configManager.isElytraEnabled();
            plugin.getConfig().set("gameplay.elytra.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            sender.sendMessage(ChatColor.GREEN + "✓ 鞘翅玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("sleep_speedup")) {
            boolean newState = !configManager.isSleepSpeedupEnabled();
            plugin.getConfig().set("gameplay.sleep_speedup.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            SleepSpeedupListener sleepSpeedupListener = plugin.getSleepSpeedupListener();
            if (sleepSpeedupListener != null) {
                if (newState) {
                    sleepSpeedupListener.startTasks();
                } else {
                    sleepSpeedupListener.stopAllTasks();
                }
            }
            sender.sendMessage(ChatColor.GREEN + "✓ 睡觉加速玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("totem_enhance")) {
            boolean newState = !configManager.isTotemEnhanceEnabled();
            plugin.getConfig().set("gameplay.totem_enhance.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            sender.sendMessage(ChatColor.GREEN + "✓ 图腾增强玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("scavenger")) {
            boolean newState = !configManager.isScavengerEnabled();
            plugin.getConfig().set("gameplay.scavenger.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            sender.sendMessage(ChatColor.GREEN + "✓ 拆解台玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        if (feature.equals("sit")) {
            boolean newState = !configManager.isSitEnabled();
            if (!newState && plugin.getSitListener() != null) {
                plugin.getSitListener().cleanupAll();
            }
            plugin.getConfig().set("gameplay.sit.enabled", newState);
            plugin.saveConfig();
            configManager.loadConfig();
            sender.sendMessage(ChatColor.GREEN + "✓ 坐下玩法已" + (newState ? "启用" : "禁用") + "！");
            return true;
        }

        sender.sendMessage(ChatColor.RED + "未知玩法: " + feature);
        sender.sendMessage(ChatColor.YELLOW + "可用玩法: " + String.join(", ", FEATURES));
        return true;
    }

    /**
     * 获取替死图腾（原 /st 命令功能）
     */
    private boolean handleSubstituteTotem(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "该指令只能由玩家执行！");
            return true;
        }

        if (!player.hasPermission("substitutetotem.get")) {
            player.sendMessage(ChatColor.RED + "你没有权限获取物品！");
            return true;
        }

        // 检查玩法是否启用
        if (!configManager.isSubstituteTotemEnabled()) {
            player.sendMessage(ChatColor.RED + "替死图腾玩法已被禁用！");
            return true;
        }

        ItemStack totem = SubstituteTotemManager.getInstance().createSubstituteTotem();
        giveItem(player, totem);
        player.sendMessage(ChatColor.GREEN + "已获得替死图腾！");
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
        return true;
    }

    /**
     * 获取君临天下金苹果（原 /emperorApple 命令功能）
     */
    private boolean handleEmperorApple(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "该指令只能由玩家执行！");
            return true;
        }

        if (!player.hasPermission("emperorapple.get")) {
            player.sendMessage(ChatColor.RED + "你没有权限获取物品！");
            return true;
        }

        // 检查君临天下金苹果玩法是否启用（独立开关，不受替死图腾开关影响）
        if (!configManager.isEmperorAppleEnabled()) {
            player.sendMessage(ChatColor.RED + "君临天下金苹果玩法已被禁用！");
            return true;
        }

        ItemStack apple = EmperorAppleManager.getInstance().createEmperorApple();
        giveItem(player, apple);
        player.sendMessage(ChatColor.GOLD + "已获得君临天下！");
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
        return true;
    }

    /**
     * 获取药水纸（管理员测试命令）
     * - potionpaper <药水效果名称> [等级]：获得一张存储该效果的药水纸
     */
    private boolean handlePotionPaper(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "该命令只能由玩家执行！");
            return true;
        }

        if (!player.hasPermission("bigeffect.bind")) {
            player.sendMessage(ChatColor.RED + "你没有权限执行此命令！");
            return true;
        }

        if (!configManager.isEffectBindEnabled()) {
            player.sendMessage(ChatColor.RED + "效果绑定玩法已被禁用！");
            return true;
        }

        if (args.length < 2) {
            player.sendMessage(ChatColor.RED + "用法: /specialgameplay potionpaper <药水效果名称> [等级]");
            player.sendMessage(ChatColor.RED + "示例: /specialgameplay potionpaper speed 2");
            return true;
        }

        String effectName = args[1].toLowerCase();
        PotionEffectType effectType = PotionEffectType.getByKey(org.bukkit.NamespacedKey.fromString(effectName));
        if (effectType == null) {
            effectType = PotionEffectType.getByKey(org.bukkit.NamespacedKey.fromString("minecraft:" + effectName));
        }
        if (effectType == null) {
            player.sendMessage(ChatColor.RED + "无效的药水效果名称: " + effectName);
            return true;
        }
        if (configManager.isEffectBlacklisted(effectType)) {
            player.sendMessage(ChatColor.YELLOW + "提示: 该效果在黑名单中，绑定后不会生效。");
        }

        int amplifier = 0;
        if (args.length >= 3) {
            try {
                amplifier = Integer.parseInt(args[2]) - 1;
                if (amplifier < 0 || amplifier > 255) {
                    player.sendMessage(ChatColor.RED + "等级必须在1-256之间！");
                    return true;
                }
            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + "无效的等级: " + args[2]);
                return true;
            }
        }

        PotionEffect effect = new PotionEffect(effectType, configManager.getEffectDurationTicks(), amplifier, false, false, true);
        ItemStack potionPaper = PotionPaperManager.getInstance().createPotionPaper(java.util.Collections.singletonList(effect));
        if (potionPaper == null) {
            player.sendMessage(ChatColor.RED + "创建药水纸失败！");
            return true;
        }

        giveItem(player, potionPaper);
        player.sendMessage(ChatColor.GREEN + "已获得药水纸: " + ChatColor.WHITE + getEffectDisplayName(effectType) + " " + getEffectRomanLevel(amplifier));
        return true;
    }

    /**
     * 为手持护甲绑定/清除/查看药水效果
     * - armorEffect <效果> [等级]
     * - armorEffect clear
     * - armorEffect list
     */
    private boolean handleArmorEffect(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "该命令只能由玩家执行！");
            return true;
        }
        if (!configManager.isArmorEffectsEnabled()) {
            player.sendMessage(ChatColor.RED + "护甲药水效果玩法已被禁用！");
            return true;
        }
        if (!player.hasPermission("armoreffect.bind")) {
            player.sendMessage(ChatColor.RED + "你没有权限执行此命令！");
            return true;
        }

        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || item.getType().isAir()) {
            player.sendMessage(ChatColor.RED + "请手持一件护甲!");
            return true;
        }

        if (args.length >= 2 && args[1].equalsIgnoreCase("clear")) {
            if (ArmorEffectData.clearEffects(item)) {
                player.getInventory().setItemInMainHand(item);
                player.sendMessage(ChatColor.GREEN + "已清除该护甲的所有药水效果!");
            } else {
                player.sendMessage(ChatColor.YELLOW + "该护甲没有绑定任何效果。");
            }
            return true;
        }

        if (args.length >= 2 && args[1].equalsIgnoreCase("list")) {
            List<PotionEffect> boundEffects = ArmorEffectData.getBoundEffects(item);
            if (boundEffects == null || boundEffects.isEmpty()) {
                player.sendMessage(ChatColor.YELLOW + "该护甲没有绑定任何效果。");
                return true;
            }
            player.sendMessage(ChatColor.YELLOW + "该护甲共绑定 " + ChatColor.WHITE + boundEffects.size() + ChatColor.YELLOW + " 个效果:");
            for (PotionEffect e : boundEffects) {
                player.sendMessage("  " + ChatColor.GRAY + "- " + getEffectDisplayName(e.getType()) + " " + getEffectRomanLevel(e.getAmplifier()));
            }
            return true;
        }

        if (args.length < 2) {
            player.sendMessage(ChatColor.RED + "用法: /specialgameplay armorEffect <药水效果名称> [等级]");
            player.sendMessage(ChatColor.RED + "子命令: clear - 清除效果, list - 查看效果");
            return true;
        }

        if (!ArmorEffectData.isArmor(item)) {
            player.sendMessage(ChatColor.RED + "手持的物品不是护甲！");
            return true;
        }

        String effectName = args[1].toLowerCase();
        PotionEffectType effectType = PotionEffectType.getByKey(org.bukkit.NamespacedKey.fromString(effectName));
        if (effectType == null) {
            effectType = PotionEffectType.getByKey(org.bukkit.NamespacedKey.fromString("minecraft:" + effectName));
        }
        if (effectType == null) {
            player.sendMessage(ChatColor.RED + "无效的药水效果名称: " + effectName);
            return true;
        }
        if (configManager.isArmorEffectBlacklisted(effectType)) {
            player.sendMessage(ChatColor.YELLOW + "提示: 该效果在黑名单中，绑定后不会生效。");
        }

        int amplifier = 0;
        if (args.length >= 3) {
            try {
                amplifier = Integer.parseInt(args[2]) - 1;
                if (amplifier < 0 || amplifier > 255) {
                    player.sendMessage(ChatColor.RED + "等级必须在1-256之间!");
                    return true;
                }
            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + "无效的等级: " + args[2]);
                return true;
            }
        }

        PotionEffect effect = new PotionEffect(effectType, configManager.getArmorEffectDurationTicks(),
                amplifier, false, false, true);
        ItemStack boundItem = ArmorEffectData.bindEffect(item, effect);
        if (boundItem != null) {
            player.getInventory().setItemInMainHand(boundItem);
            player.sendMessage(ChatColor.GREEN + "成功为护甲绑定效果: " + ChatColor.WHITE
                    + getEffectDisplayName(effectType) + " " + getEffectRomanLevel(amplifier));
        } else {
            player.sendMessage(ChatColor.RED + "绑定失败!");
        }
        return true;
    }

    /**
     * 打开拆解台
     */
    private boolean handleScavenge(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "该命令只能由玩家执行！");
            return true;
        }
        if (!player.hasPermission("specialgameplay.scavenger.use")) {
            player.sendMessage(ChatColor.RED + "你没有权限使用拆解台！");
            return true;
        }
        if (!configManager.isScavengerEnabled()) {
            player.sendMessage(ChatColor.RED + "拆解台玩法已被禁用！");
            return true;
        }
        if (plugin.getScavengerListener() != null) {
            plugin.getScavengerListener().openGui(player);
        }
        return true;
    }

    /**
     * 获取玩家头颅（管理员命令）
     * - head：获取自己的头颅
     * - head <玩家名>：获取指定玩家的头颅
     */
    private boolean handleHead(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "该命令只能由玩家执行！");
            return true;
        }

        if (!player.hasPermission("specialgameplay.admin")) {
            player.sendMessage(ChatColor.RED + "你没有权限获取其他玩家的头颅！");
            return true;
        }

        // 检查头颅获取玩法是否启用
        if (!configManager.isHeadEnabled()) {
            player.sendMessage(ChatColor.RED + "头颅获取玩法已被禁用！");
            return true;
        }

        // 未指定玩家名：获取自己的头颅
        if (args.length < 2) {
            ItemStack head = PlayerHeadManager.createPlayerHead(player);
            giveItem(player, head);
            player.sendMessage(ChatColor.GREEN + "已获得你的头颅！");
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
            return true;
        }

        // 指定玩家名：优先查找在线玩家，其次查找离线玩家
        String targetName = args[1];
        OfflinePlayer owner = plugin.getServer().getPlayerExact(targetName);
        if (owner == null) {
            owner = plugin.getServer().getOfflinePlayer(targetName);
            // 玩家从未加入过服务器则提示未找到
            if (!owner.hasPlayedBefore()) {
                player.sendMessage(ChatColor.RED + "未找到玩家: " + targetName);
                return true;
            }
        }

        ItemStack head = PlayerHeadManager.createPlayerHead(owner);
        giveItem(player, head);
        player.sendMessage(ChatColor.GREEN + "已获得 " + ChatColor.WHITE + owner.getName() + ChatColor.GREEN + " 的头颅！");
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
        return true;
    }

    /**
     * 效果绑定（原 /bindEffect 命令功能）
     * - bindEffect <药水效果名称> [等级]：为手持物品绑定药水效果
     * - bindEffect clear：清除手持物品的所有绑定效果
     * - bindEffect list：查看手持物品的绑定效果
     */
    private boolean handleBindEffect(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "该命令只能由玩家执行!");
            return true;
        }

        // 检查玩法是否启用
        if (!configManager.isEffectBindEnabled()) {
            player.sendMessage(ChatColor.RED + "效果绑定玩法已被禁用!");
            return true;
        }

        // 检查权限
        if (!player.hasPermission("bigeffect.bind")) {
            player.sendMessage(ChatColor.RED + "你没有权限执行此命令!");
            return true;
        }

        // 获取玩家手中的物品
        ItemStack item = player.getInventory().getItemInMainHand();

        // 处理 clear 子命令：清除主手物品的所有绑定效果
        if (args.length >= 2 && args[1].equalsIgnoreCase("clear")) {
            if (item == null || item.getType().isAir()) {
                player.sendMessage(ChatColor.RED + "请手持一个物品!");
                return true;
            }
            if (EffectData.clearEffects(item)) {
                player.getInventory().setItemInMainHand(item);
                player.sendMessage(ChatColor.GREEN + "已清除该物品的所有绑定效果!");
            } else {
                player.sendMessage(ChatColor.YELLOW + "该物品没有绑定任何效果。");
            }
            return true;
        }

        // 处理 list 子命令：列出主手物品的绑定效果
        if (args.length >= 2 && args[1].equalsIgnoreCase("list")) {
            if (item == null || item.getType().isAir()) {
                player.sendMessage(ChatColor.RED + "请手持一个物品!");
                return true;
            }
            List<PotionEffect> boundEffects = EffectData.getBoundEffects(item);
            if (boundEffects == null || boundEffects.isEmpty()) {
                player.sendMessage(ChatColor.YELLOW + "该物品没有绑定任何效果。");
                return true;
            }
            player.sendMessage(ChatColor.YELLOW + "该物品共绑定 " + ChatColor.WHITE + boundEffects.size() + ChatColor.YELLOW + " 个效果:");
            for (PotionEffect e : boundEffects) {
                player.sendMessage("  " + ChatColor.GRAY + "- " + getEffectDisplayName(e.getType()) + " " + getEffectRomanLevel(e.getAmplifier()));
            }
            return true;
        }

        // 检查参数
        if (args.length < 2) {
            player.sendMessage(ChatColor.RED + "用法: /specialgameplay bindEffect <药水效果名称> [等级]");
            player.sendMessage(ChatColor.RED + "示例: /specialgameplay bindEffect speed 2");
            player.sendMessage(ChatColor.RED + "子命令: clear - 清除绑定效果, list - 查看绑定效果");
            return true;
        }

        if (item == null || item.getType().isAir()) {
            player.sendMessage(ChatColor.RED + "请手持一个物品!");
            return true;
        }

        // 解析药水效果名称
        String effectName = args[1].toLowerCase();
        PotionEffectType effectType = PotionEffectType.getByKey(org.bukkit.NamespacedKey.fromString(effectName));

        if (effectType == null) {
            // 尝试添加 minecraft: 前缀
            effectType = PotionEffectType.getByKey(org.bukkit.NamespacedKey.fromString("minecraft:" + effectName));
        }

        if (effectType == null) {
            player.sendMessage(ChatColor.RED + "无效的药水效果名称: " + effectName);
            player.sendMessage(ChatColor.RED + "可用效果示例: speed, strength, regeneration, jump_boost, invisibility");
            return true;
        }
        if (configManager.isEffectBlacklisted(effectType)) {
            player.sendMessage(ChatColor.YELLOW + "提示: 该效果在黑名单中，绑定后不会生效。");
        }

        // 解析等级（默认为1）
        int amplifier = 0; // 0表示等级I, 1表示等级II
        if (args.length >= 3) {
            try {
                amplifier = Integer.parseInt(args[2]) - 1; // 转换为内部等级(0-based)
                if (amplifier < 0 || amplifier > 255) {
                    player.sendMessage(ChatColor.RED + "等级必须在1-256之间!");
                    return true;
                }
            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + "无效的等级: " + args[2]);
                return true;
            }
        }

        // 使用配置文件中的持续时间
        int duration = configManager.getEffectDurationTicks();
        PotionEffect effect = new PotionEffect(effectType, duration, amplifier, false, false, true);

        // 绑定效果到物品（会追加到现有绑定效果中）
        ItemStack boundItem = EffectData.bindEffect(item, effect);

        if (boundItem != null) {
            player.getInventory().setItemInMainHand(boundItem);
            player.sendMessage(ChatColor.GREEN + "成功为物品绑定效果: " + ChatColor.WHITE + getEffectDisplayName(effectType));
            player.sendMessage(ChatColor.GREEN + "等级: " + ChatColor.WHITE + (amplifier + 1)
                    + ChatColor.GREEN + " 持续时间: " + ChatColor.WHITE + (duration / 20.0) + "秒");

            // 显示当前物品的所有绑定效果
            List<PotionEffect> allEffects = EffectData.getBoundEffects(boundItem);
            if (allEffects != null && allEffects.size() > 1) {
                player.sendMessage(ChatColor.YELLOW + "当前物品共绑定 " + ChatColor.WHITE + allEffects.size() + ChatColor.YELLOW + " 个效果:");
                for (PotionEffect e : allEffects) {
                    player.sendMessage("  " + ChatColor.GRAY + "- " + getEffectDisplayName(e.getType()) + " " + getEffectRomanLevel(e.getAmplifier()));
                }
            }
        } else {
            player.sendMessage(ChatColor.RED + "绑定失败!");
        }

        return true;
    }

    private void giveItem(Player player, ItemStack item) {
        if (item == null) {
            return;
        }
        java.util.Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        for (ItemStack left : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), left);
        }
    }

    private void sendHelpMessage(CommandSender sender) {
        sender.sendMessage(ChatColor.GOLD + "=== SpecialGameplay 命令帮助 ===");
        sender.sendMessage(ChatColor.YELLOW + "/specialgameplay reload " + ChatColor.WHITE + "- 重新加载配置文件");
        sender.sendMessage(ChatColor.YELLOW + "/specialgameplay status " + ChatColor.WHITE + "- 查看所有玩法状态");
        sender.sendMessage(ChatColor.YELLOW + "/specialgameplay toggle <玩法名> " + ChatColor.WHITE + "- 切换玩法的启用/禁用状态");
        sender.sendMessage(ChatColor.YELLOW + "/specialgameplay st " + ChatColor.WHITE + "- 获取替死图腾");
        sender.sendMessage(ChatColor.YELLOW + "/specialgameplay gap " + ChatColor.WHITE + "- 获取君临天下金苹果");
        sender.sendMessage(ChatColor.YELLOW + "/specialgameplay bindEffect <效果> [等级] " + ChatColor.WHITE + "- 为手持物品绑定效果");
        sender.sendMessage(ChatColor.YELLOW + "/specialgameplay bindEffect clear|list " + ChatColor.WHITE + "- 清除/查看绑定效果");
        sender.sendMessage(ChatColor.YELLOW + "/specialgameplay potionpaper <效果> [等级] " + ChatColor.WHITE + "- 获得一张药水纸");
        sender.sendMessage(ChatColor.YELLOW + "/specialgameplay armorEffect <效果> [等级] | clear | list " + ChatColor.WHITE + "- 为手持护甲绑定/清除/查看效果");
        sender.sendMessage(ChatColor.YELLOW + "/specialgameplay scavenge " + ChatColor.WHITE + "- 打开拆解台");
        sender.sendMessage(ChatColor.YELLOW + "/specialgameplay head [玩家名] " + ChatColor.WHITE + "- 获取玩家头颅（管理员）");
        sender.sendMessage(ChatColor.GRAY + "可用玩法: " + String.join(", ", FEATURES));
        sender.sendMessage(ChatColor.GRAY + "权限节点: specialgameplay.admin / substitutetotem.get / emperorapple.get / bigeffect.bind / armoreffect.bind / specialgameplay.scavenger.use");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            // 第一级命令补全
            String input = args[0].toLowerCase();
            for (String sub : Arrays.asList("reload", "status", "toggle", "st", "gap", "bindEffect", "potionpaper", "armorEffect", "scavenge", "head")) {
                if (sub.toLowerCase().startsWith(input)) {
                    completions.add(sub);
                }
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("toggle")) {
            // 第二级参数补全（玩法名）
            String input = args[1].toLowerCase();
            for (String feature : FEATURES) {
                if (feature.toLowerCase().startsWith(input)) {
                    completions.add(feature);
                }
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("bindEffect")) {
            // 补全药水效果名称和子命令
            String input = args[1].toLowerCase();
            for (String effect : ALL_EFFECTS) {
                if (effect.toLowerCase().startsWith(input)) {
                    completions.add(effect);
                }
            }
            for (String sub : BIND_SUBCOMMANDS) {
                if (sub.startsWith(input)) {
                    completions.add(sub);
                }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("bindEffect")) {
            // 补全等级
            completions.addAll(LEVEL_SUGGESTIONS);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("potionpaper")) {
            // 补全药水效果名称
            String input = args[1].toLowerCase();
            for (String effect : ALL_EFFECTS) {
                if (effect.toLowerCase().startsWith(input)) {
                    completions.add(effect);
                }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("potionpaper")) {
            // 补全等级
            completions.addAll(LEVEL_SUGGESTIONS);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("armorEffect")) {
            String input = args[1].toLowerCase();
            for (String effect : ALL_EFFECTS) {
                if (effect.toLowerCase().startsWith(input)) {
                    completions.add(effect);
                }
            }
            for (String sub : BIND_SUBCOMMANDS) {
                if (sub.startsWith(input)) {
                    completions.add(sub);
                }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("armorEffect")) {
            completions.addAll(LEVEL_SUGGESTIONS);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("head")) {
            // 补全在线玩家名
            String input = args[1].toLowerCase();
            for (Player online : plugin.getServer().getOnlinePlayers()) {
                if (online.getName().toLowerCase().startsWith(input)) {
                    completions.add(online.getName());
                }
            }
        }

        return completions;
    }

    private boolean handleStatus(CommandSender sender) {
        if (!sender.hasPermission("specialgameplay.status")) {
            sender.sendMessage(ChatColor.RED + "你没有权限使用此命令！");
            return true;
        }
        sender.sendMessage(ChatColor.GOLD + "=== SpecialGameplay 状态 ===");

        // 火焰弹状态
        sender.sendMessage(ChatColor.YELLOW + "火焰弹玩法: " +
                (configManager.isFireballEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isFireballEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  速度: " + ChatColor.WHITE + configManager.getFireballSpeed());
            sender.sendMessage(ChatColor.YELLOW + "  伤害: " + ChatColor.WHITE + configManager.getFireballDamage());
            sender.sendMessage(ChatColor.YELLOW + "  冷却: " + ChatColor.WHITE + configManager.getFireballCooldown() + " ticks");
        }

        // 骑乘状态
        sender.sendMessage(ChatColor.YELLOW + "骑乘玩法: " +
                (configManager.isRideEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isRideEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  速度: " + ChatColor.WHITE + configManager.getRideSpeed());
            sender.sendMessage(ChatColor.YELLOW + "  跳跃力度: " + ChatColor.WHITE + configManager.getRideJumpStrength());
            sender.sendMessage(ChatColor.YELLOW + "  冷却: " + ChatColor.WHITE + configManager.getRideCooldown() + " ticks");
            sender.sendMessage(ChatColor.YELLOW + "  蹲下下马: " +
                    (configManager.isRideSneakToDismount() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗"));
        }

        // 替死图腾状态
        sender.sendMessage(ChatColor.YELLOW + "替死图腾玩法: " +
                (configManager.isSubstituteTotemEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isSubstituteTotemEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  合成配方: " +
                    (configManager.isSubstituteTotemCraftingEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
            sender.sendMessage(ChatColor.YELLOW + "  攻击者图腾保护: " +
                    (configManager.isAttackerTotemProtectionEnabled() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗"));
            sender.sendMessage(ChatColor.YELLOW + "  使用次数限制: " +
                    (configManager.isSubstituteTotemUseLimitEnabled()
                            ? ChatColor.GREEN + "✓ (" + configManager.getSubstituteTotemMaxUses() + "次)"
                            : ChatColor.RED + "✗ 无限"));
        }

        // 效果绑定状态
        sender.sendMessage(ChatColor.YELLOW + "效果绑定玩法: " +
                (configManager.isEffectBindEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isEffectBindEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  效果持续时间: " + ChatColor.WHITE + configManager.getEffectDurationTicks() + " ticks");
            sender.sendMessage(ChatColor.YELLOW + "  刷新间隔: " + ChatColor.WHITE + configManager.getRefreshIntervalTicks() + " ticks");
            sender.sendMessage(ChatColor.YELLOW + "  刷新阈值: " + ChatColor.WHITE + configManager.getRefreshThresholdTicks() + " ticks");
            sender.sendMessage(ChatColor.YELLOW + "  药水纸合成: " +
                    (configManager.isPotionPaperCraftingEnabled() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗"));
            sender.sendMessage(ChatColor.YELLOW + "  药水纸铁砧: " +
                    (configManager.isPotionPaperAnvilEnabled() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗"));
            sender.sendMessage(ChatColor.YELLOW + "  附加失败率: " + ChatColor.WHITE + String.format("%.0f%%", configManager.getPotionPaperApplyFailRate() * 100));
            sender.sendMessage(ChatColor.YELLOW + "  耐久掉效果概率: " + ChatColor.WHITE + String.format("%.0f%%", configManager.getPotionPaperDurabilityLossRate() * 100));
            if (!configManager.getEffectBindBlacklist().isEmpty()) {
                sender.sendMessage(ChatColor.YELLOW + "  黑名单效果: " + ChatColor.WHITE + String.join(", ", configManager.getEffectBindBlacklist()));
            }
        }

        // 君临天下金苹果状态
        sender.sendMessage(ChatColor.YELLOW + "君临天下金苹果玩法: " +
                (configManager.isEmperorAppleEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isEmperorAppleEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  使用次数限制: " +
                    (configManager.isEmperorAppleUseLimitEnabled()
                            ? ChatColor.GREEN + "✓ (" + configManager.getEmperorAppleMaxUses() + "次)"
                            : ChatColor.RED + "✗ 无限"));
        }

        // 贴贴状态
        sender.sendMessage(ChatColor.YELLOW + "贴贴玩法: " +
                (configManager.isLoveEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isLoveEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  最大距离: " + ChatColor.WHITE + configManager.getLoveMaxDistance() + " 格");
            sender.sendMessage(ChatColor.YELLOW + "  持续靠近时长: " + ChatColor.WHITE + configManager.getLoveDurationSeconds() + " 秒");
            sender.sendMessage(ChatColor.YELLOW + "  检查间隔: " + ChatColor.WHITE + configManager.getLoveCheckInterval() + " ticks");
            sender.sendMessage(ChatColor.YELLOW + "  旁观者模式: " + ChatColor.WHITE + "不参与贴贴");
        }

        // 电梯告示牌状态
        sender.sendMessage(ChatColor.YELLOW + "电梯告示牌玩法: " +
                (configManager.isElevatorEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isElevatorEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  冷却: " + ChatColor.WHITE + configManager.getElevatorCooldownMs() + " ms");
            sender.sendMessage(ChatColor.YELLOW + "  最大搜索距离: " + ChatColor.WHITE + configManager.getElevatorMaxSearchDistance() + " 格");
        }

        // 护甲药水效果状态
        sender.sendMessage(ChatColor.YELLOW + "护甲药水效果玩法: " +
                (configManager.isArmorEffectsEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isArmorEffectsEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  效果持续时间: " + ChatColor.WHITE + configManager.getArmorEffectDurationTicks() + " ticks");
            sender.sendMessage(ChatColor.YELLOW + "  刷新间隔: " + ChatColor.WHITE + configManager.getArmorEffectRefreshIntervalTicks() + " ticks");
        }

        // 鞘翅状态
        sender.sendMessage(ChatColor.YELLOW + "鞘翅玩法: " +
                (configManager.isElytraEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isElytraEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  弹射: " + (configManager.isElytraLaunchEnabled() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗")
                    + ChatColor.YELLOW + "  推进: " + (configManager.isElytraBoostEnabled() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗"));
            sender.sendMessage(ChatColor.YELLOW + "  最大速度: " + ChatColor.WHITE + configManager.getElytraMaxSpeed());
        }

        // 睡觉加速状态
        sender.sendMessage(ChatColor.YELLOW + "睡觉加速玩法: " +
                (configManager.isSleepSpeedupEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isSleepSpeedupEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  基础加速速度: " + ChatColor.WHITE + configManager.getSleepSpeedupBaseSpeed());
            sender.sendMessage(ChatColor.YELLOW + "  夜晚开始时间: " + ChatColor.WHITE + configManager.getSleepSpeedupNightStartsAt() + " ticks");
        }

        // 图腾增强状态
        sender.sendMessage(ChatColor.YELLOW + "图腾增强玩法: " +
                (configManager.isTotemEnhanceEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isTotemEnhanceEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  背包触发: " + (configManager.isTotemRemoveFromInventory() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗")
                    + ChatColor.YELLOW + "  冷却: " + ChatColor.WHITE + configManager.getTotemCooldownSeconds() + " 秒");
            sender.sendMessage(ChatColor.YELLOW + "  预激活: " + (configManager.isTotemWarmupEnabled() ? ChatColor.GREEN + "✓ " + configManager.getTotemWarmupSeconds() + " 秒" : ChatColor.RED + "✗")
                    + ChatColor.YELLOW + "  虚空保护: " + (configManager.isTotemProtectFromVoid() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗"));
        }

        // 拆解台状态
        sender.sendMessage(ChatColor.YELLOW + "拆解台玩法: " +
                (configManager.isScavengerEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isScavengerEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  材料返还率: " + ChatColor.WHITE + String.format("%.0f%%", configManager.getScavengerIngredientReturnChance() * 100));
            sender.sendMessage(ChatColor.YELLOW + "  损坏基准率: " + ChatColor.WHITE + String.format("%.0f%%", configManager.getScavengerItemBreakChanceBase() * 100));
        }

        // 坐下玩法状态
        sender.sendMessage(ChatColor.YELLOW + "坐下玩法: " +
                (configManager.isSitEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        if (configManager.isSitEnabled()) {
            sender.sendMessage(ChatColor.YELLOW + "  台阶: " + (configManager.isSitAllowStairs() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗")
                    + ChatColor.YELLOW + "  半砖: " + (configManager.isSitAllowSlabs() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗")
                    + ChatColor.YELLOW + "  地毯: " + (configManager.isSitAllowCarpets() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗")
                    + ChatColor.YELLOW + "  床: " + (configManager.isSitAllowBeds() ? ChatColor.GREEN + "✓" : ChatColor.RED + "✗"));
            sender.sendMessage(ChatColor.YELLOW + "  最大距离: " + ChatColor.WHITE + configManager.getSitMaxRange() + " 格");
        }

        // 头颅获取状态
        sender.sendMessage(ChatColor.YELLOW + "头颅获取玩法: " +
                (configManager.isHeadEnabled() ? ChatColor.GREEN + "✓ 启用" : ChatColor.RED + "✗ 禁用"));
        return true;
    }

    /**
     * 获取药水效果的等级(罗马数字)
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
