package top.mcocet.specialGameplay.config;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class ConfigManager {

    private final JavaPlugin plugin;
    private FileConfiguration config;

    // 火焰弹配置
    private boolean fireballEnabled;
    private double fireballSpeed;
    private double fireballDamage;
    private int fireballCooldown;
    private int fireballConsumeAmount;
    private boolean fireballPlaySound;
    private boolean fireballShowParticles;
    private boolean fireballCreativeInfinite;
    private boolean fireballSilentCooldown;
    private boolean fireballCancelEvent;

    // 骑乘配置
    private boolean rideEnabled;
    private double rideSpeed;
    private double rideJumpStrength;
    private int rideCooldown;
    private boolean rideSneakToDismount;
    private double rideHeightOffset;
    private double rideDismountOffsetY;
    private double rideDismountOffsetZ;
    private boolean rideDismountOnDamage;
    private boolean rideRestoreFlight;
    private boolean rideDisallowSneakingTarget;
    private boolean ridePlaySound;

    // 替死图腾配置
    private boolean substituteTotemEnabled;
    private boolean substituteTotemCraftingRecipe;
    private boolean attackerTotemProtection;
    private boolean emperorAppleEnabled;
    private boolean substituteTotemUseLimitEnabled;
    private int substituteTotemMaxUses;
    private boolean emperorAppleUseLimitEnabled;
    private int emperorAppleMaxUses;
    private int totemRetaliationDelay;
    private boolean totemRetaliateMonsters;
    private boolean substituteTotemShowRemainingUses;
    private boolean emperorAppleShowRemainingUses;

    // 效果绑定配置
    private boolean effectBindEnabled;
    private int effectDurationTicks;
    private int refreshIntervalTicks;
    private int refreshThresholdTicks;
    private boolean effectBindCheckInventory;
    private boolean effectBindShowParticles;
    private boolean effectBindClearOnQuit;
    private List<String> effectBindBlacklist = new ArrayList<>();

    // 药水纸配置
    private boolean potionPaperCraftingEnabled;
    private boolean potionPaperAnvilEnabled;
    private double potionPaperApplyFailRate;
    private double potionPaperDurabilityLossRate;

    // 贴贴玩法配置
    private boolean loveEnabled;
    private double loveMaxDistance;
    private int loveCheckInterval;
    private int loveDurationSeconds;

    // 头颅获取配置
    private boolean headEnabled;

    // 电梯告示牌配置
    private boolean elevatorEnabled;
    private List<String> elevatorIndicators = new ArrayList<>();
    private long elevatorCooldownMs;
    private int elevatorMaxSearchDistance;
    private boolean elevatorPlaySound;
    private boolean elevatorShowParticles;

    // 护甲药水效果配置
    private boolean armorEffectsEnabled;
    private int armorEffectDurationTicks;
    private int armorEffectRefreshIntervalTicks;
    private int armorEffectRefreshThresholdTicks;
    private boolean armorEffectShowParticles;
    private List<String> armorEffectBlacklist = new ArrayList<>();

    // 鞘翅玩法配置
    private boolean elytraEnabled;
    private boolean elytraLaunchEnabled;
    private Material elytraLaunchItem;
    private int elytraLaunchChargeMs;
    private double elytraLaunchPower;
    private boolean elytraBoostEnabled;
    private Material elytraBoostItem;
    private int elytraBoostExpCost;
    private double elytraBoostMultiplier;
    private double elytraSuperBoostMultiplier;
    private double elytraMaxSpeed;
    private boolean elytraConsumeItem;
    private boolean elytraShowSpeedActionbar;
    private int elytraSpeedActionbarIntervalTicks;

    // 睡觉加速配置
    private boolean sleepSpeedupEnabled;
    private List<String> sleepSpeedupWorlds = new ArrayList<>();
    private boolean sleepSpeedupOnlyDuringNight;
    private int sleepSpeedupNightStartsAt;
    private String sleepSpeedupMinSleepers;
    private int sleepSpeedupBaseSpeed;
    private int sleepSpeedupMinSpeed;
    private boolean sleepSpeedupInform;
    private int sleepSpeedupInformDelaySeconds;

    // 图腾增强配置
    private boolean totemEnhanceEnabled;
    private boolean totemRemoveFromInventory;
    private boolean totemRequirePermission;
    private int totemCooldownSeconds;
    private boolean totemWarmupEnabled;
    private int totemWarmupSeconds;
    private boolean totemProtectFromVoid;
    private List<String> totemDisabledWorlds = new ArrayList<>();
    private int totemEffectRegenerationSeconds;
    private int totemEffectAbsorptionSeconds;
    private int totemEffectFireResistanceSeconds;

    // 坐下玩法配置
    private boolean sitEnabled;
    private boolean sitAllowStairs;
    private boolean sitAllowSlabs;
    private boolean sitAllowCarpets;
    private boolean sitAllowBeds;
    private boolean sitRequireEmptyHand;
    private double sitMaxRange;
    private boolean sitRemoveOnDamage;

    // 拆解/提取附魔配置
    private boolean scavengerEnabled;
    private double scavengerIngredientReturnChance;
    private double scavengerItemBreakChanceBase;
    private double scavengerItemBreakChancePerEnchant;
    private double scavengerItemBreakChancePerLevel;
    private double scavengerItemBreakChanceMax;
    private double scavengerEnchantFailChanceBase;
    private double scavengerEnchantFailChancePerLevel;
    private double scavengerEnchantFailChanceMax;
    private double scavengerEnchantDowngradeChance;
    private int scavengerExpCost;
    private List<String> scavengerBlacklist = new ArrayList<>();

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadConfig() {
        plugin.saveDefaultConfig();
        config = plugin.getConfig();

        // 加载火焰弹配置
        fireballEnabled = config.getBoolean("gameplay.fireball.enabled", true);
        fireballSpeed = config.getDouble("gameplay.fireball.speed", 2.0);
        fireballDamage = config.getDouble("gameplay.fireball.damage", 5.0);
        fireballCooldown = config.getInt("gameplay.fireball.cooldown", 20);
        fireballConsumeAmount = Math.max(0, config.getInt("gameplay.fireball.consume-amount", 1));
        fireballPlaySound = config.getBoolean("gameplay.fireball.play-sound", true);
        fireballShowParticles = config.getBoolean("gameplay.fireball.show-particles", true);
        fireballCreativeInfinite = config.getBoolean("gameplay.fireball.creative-infinite", true);
        fireballSilentCooldown = config.getBoolean("gameplay.fireball.silent-cooldown", true);
        fireballCancelEvent = config.getBoolean("gameplay.fireball.cancel-event", true);

        // 加载骑乘配置
        rideEnabled = config.getBoolean("gameplay.ride.enabled", true);
        rideSpeed = config.getDouble("gameplay.ride.speed", 0.2);
        rideJumpStrength = config.getDouble("gameplay.ride.jumpStrength", 0.5);
        rideCooldown = config.getInt("gameplay.ride.cooldown", 60);
        rideSneakToDismount = config.getBoolean("gameplay.ride.sneakToDismount", true);
        rideHeightOffset = config.getDouble("gameplay.ride.height-offset", 1.2);
        rideDismountOffsetY = config.getDouble("gameplay.ride.dismount-offset-y", 0.5);
        rideDismountOffsetZ = config.getDouble("gameplay.ride.dismount-offset-z", 1.0);
        rideDismountOnDamage = config.getBoolean("gameplay.ride.dismount-on-damage", true);
        rideRestoreFlight = config.getBoolean("gameplay.ride.restore-flight", true);
        rideDisallowSneakingTarget = config.getBoolean("gameplay.ride.disallow-sneaking-target", true);
        ridePlaySound = config.getBoolean("gameplay.ride.play-sound", true);

        // 加载替死图腾配置
        // 兼容原版 SubstituteTotem 插件：若新路径不存在，回退读取原版顶层配置键
        substituteTotemEnabled = config.getBoolean("gameplay.substitute_totem.enabled", true);
        substituteTotemCraftingRecipe = config.getBoolean("gameplay.substitute_totem.enable-crafting-recipe",
                config.getBoolean("enable-crafting-recipe", true));
        attackerTotemProtection = config.getBoolean("gameplay.substitute_totem.attacker-totem-protection",
                config.getBoolean("attacker-totem-protection", true));
        // 君临天下金苹果玩法完全独立：只读取自己的配置节，不回退到替死图腾配置
        emperorAppleEnabled = config.getBoolean("gameplay.emperor_apple.enabled", true);
        // 替死图腾独立使用次数限制（兼容原版 SubstituteTotem 顶层键）
        substituteTotemUseLimitEnabled = config.getBoolean("gameplay.substitute_totem.enable-use-limit",
                config.getBoolean("enable-use-limit", false));
        substituteTotemMaxUses = Math.max(1, config.getInt("gameplay.substitute_totem.max-uses", 27));
        // 君临天下金苹果独立使用次数限制（与替死图腾完全独立，互不影响）
        emperorAppleUseLimitEnabled = config.getBoolean("gameplay.emperor_apple.enable-use-limit", false);
        emperorAppleMaxUses = Math.max(1, config.getInt("gameplay.emperor_apple.max-uses", 64));
        totemRetaliationDelay = Math.max(0, config.getInt("gameplay.substitute_totem.retaliation-delay", 1));
        totemRetaliateMonsters = config.getBoolean("gameplay.substitute_totem.retaliate-monsters", true);
        substituteTotemShowRemainingUses = config.getBoolean("gameplay.substitute_totem.show-remaining-uses", false);
        emperorAppleShowRemainingUses = config.getBoolean("gameplay.emperor_apple.show-remaining-uses", false);

        // 加载效果绑定配置
        // 兼容原版 BigEffect 插件：若新路径不存在，回退读取原版顶层配置键
        effectBindEnabled = config.getBoolean("gameplay.effect_bind.enabled", true);
        effectDurationTicks = config.getInt("gameplay.effect_bind.effect_duration_ticks",
                config.getInt("effect_duration_ticks", 200));
        refreshIntervalTicks = config.getInt("gameplay.effect_bind.refresh_interval_ticks",
                config.getInt("refresh_interval_ticks", 100));
        refreshThresholdTicks = config.getInt("gameplay.effect_bind.refresh_threshold_ticks",
                config.getInt("refresh_threshold_ticks", 160));
        effectBindCheckInventory = config.getBoolean("gameplay.effect_bind.check-inventory", true);
        effectBindShowParticles = config.getBoolean("gameplay.effect_bind.show-particles", true);
        effectBindClearOnQuit = config.getBoolean("gameplay.effect_bind.clear-effects-on-quit", false);

        // 加载黑名单药水效果（统一转为小写，兼容 "speed" / "minecraft:speed" / "SPEED" 写法）
        effectBindBlacklist = config.getStringList("gameplay.effect_bind.blacklist").stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(String::toLowerCase)
                .collect(Collectors.toList());

        // 加载药水纸配置
        potionPaperCraftingEnabled = config.getBoolean("gameplay.effect_bind.potion-paper.crafting-enabled", true);
        potionPaperAnvilEnabled = config.getBoolean("gameplay.effect_bind.potion-paper.anvil-enabled", true);
        potionPaperApplyFailRate = clampProbability(config.getDouble("gameplay.effect_bind.potion-paper.apply-fail-rate", 0.0));
        potionPaperDurabilityLossRate = clampProbability(config.getDouble("gameplay.effect_bind.potion-paper.durability-loss-rate", 0.0));

        // 加载贴贴玩法配置（完全独立）
        loveEnabled = config.getBoolean("gameplay.love.enabled", true);
        loveMaxDistance = Math.max(0.5, config.getDouble("gameplay.love.max-distance", 2.0));
        loveCheckInterval = Math.max(1, config.getInt("gameplay.love.check-interval", 5));
        // 玩家需要持续靠近的时长（秒），达到后才生成爱心
        loveDurationSeconds = Math.max(0, config.getInt("gameplay.love.duration-seconds", 5));

        // 加载头颅获取配置
        headEnabled = config.getBoolean("gameplay.head.enabled", true);

        // 加载电梯配置
        elevatorEnabled = config.getBoolean("gameplay.elevator.enabled", true);
        elevatorIndicators = config.getStringList("gameplay.elevator.indicators").stream()
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        if (elevatorIndicators.isEmpty()) {
            elevatorIndicators = new ArrayList<>(List.of("[Elevator]", "[电梯]"));
        }
        elevatorCooldownMs = Math.max(0L, config.getLong("gameplay.elevator.cooldown-ms", 500L));
        elevatorMaxSearchDistance = Math.max(1, config.getInt("gameplay.elevator.max-search-distance", 256));
        elevatorPlaySound = config.getBoolean("gameplay.elevator.play-sound", true);
        elevatorShowParticles = config.getBoolean("gameplay.elevator.show-particles", true);

        // 加载护甲药水效果配置
        armorEffectsEnabled = config.getBoolean("gameplay.armor_effects.enabled", true);
        armorEffectDurationTicks = Math.max(1, config.getInt("gameplay.armor_effects.effect-duration-ticks", 200));
        armorEffectRefreshIntervalTicks = Math.max(1, config.getInt("gameplay.armor_effects.refresh-interval-ticks", 100));
        armorEffectRefreshThresholdTicks = Math.max(0, config.getInt("gameplay.armor_effects.refresh-threshold-ticks", 160));
        armorEffectShowParticles = config.getBoolean("gameplay.armor_effects.show-particles", true);
        armorEffectBlacklist = config.getStringList("gameplay.armor_effects.blacklist").stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(String::toLowerCase)
                .collect(Collectors.toList());

        // 加载鞘翅玩法配置
        elytraEnabled = config.getBoolean("gameplay.elytra.enabled", true);
        elytraLaunchEnabled = config.getBoolean("gameplay.elytra.launch-enabled", true);
        elytraLaunchItem = parseMaterial("gameplay.elytra.launch-item", Material.AIR);
        elytraLaunchChargeMs = Math.max(0, config.getInt("gameplay.elytra.launch-charge-ms", 1000));
        elytraLaunchPower = Math.max(0.1, config.getDouble("gameplay.elytra.launch-power", 1.5));
        elytraBoostEnabled = config.getBoolean("gameplay.elytra.boost-enabled", true);
        elytraBoostItem = parseMaterial("gameplay.elytra.boost-item", Material.FEATHER);
        elytraBoostExpCost = Math.max(0, config.getInt("gameplay.elytra.boost-exp-cost", 1));
        elytraBoostMultiplier = Math.max(0.1, config.getDouble("gameplay.elytra.boost-multiplier", 1.6));
        elytraSuperBoostMultiplier = Math.max(0.1, config.getDouble("gameplay.elytra.super-boost-multiplier", 2.2));
        elytraMaxSpeed = Math.max(0.1, config.getDouble("gameplay.elytra.max-speed", 2.5));
        elytraConsumeItem = config.getBoolean("gameplay.elytra.consume-item", false);
        elytraShowSpeedActionbar = config.getBoolean("gameplay.elytra.show-speed-actionbar", true);
        elytraSpeedActionbarIntervalTicks = Math.max(1, config.getInt("gameplay.elytra.speed-actionbar-interval-ticks", 10));

        // 加载睡觉加速配置
        sleepSpeedupEnabled = config.getBoolean("gameplay.sleep_speedup.enabled", true);
        sleepSpeedupWorlds = config.getStringList("gameplay.sleep_speedup.worlds").stream()
                .map(s -> s.toLowerCase())
                .collect(Collectors.toList());
        sleepSpeedupOnlyDuringNight = config.getBoolean("gameplay.sleep_speedup.only-during-night", true);
        sleepSpeedupNightStartsAt = Math.max(0, config.getInt("gameplay.sleep_speedup.night-starts-at", 12542));
        sleepSpeedupMinSleepers = config.getString("gameplay.sleep_speedup.min-sleepers", "50%");
        sleepSpeedupBaseSpeed = Math.max(1, config.getInt("gameplay.sleep_speedup.base-speed", 100));
        sleepSpeedupMinSpeed = Math.max(1, config.getInt("gameplay.sleep_speedup.min-speed", 5));
        sleepSpeedupInform = config.getBoolean("gameplay.sleep_speedup.inform", true);
        sleepSpeedupInformDelaySeconds = Math.max(0, config.getInt("gameplay.sleep_speedup.inform-delay-seconds", 30));

        // 加载图腾增强配置
        totemEnhanceEnabled = config.getBoolean("gameplay.totem_enhance.enabled", true);
        totemRemoveFromInventory = config.getBoolean("gameplay.totem_enhance.remove-from-inventory", true);
        totemRequirePermission = config.getBoolean("gameplay.totem_enhance.require-permission", false);
        totemCooldownSeconds = Math.max(0, config.getInt("gameplay.totem_enhance.cooldown-seconds", 30));
        totemWarmupEnabled = config.getBoolean("gameplay.totem_enhance.warmup-enabled", true);
        totemWarmupSeconds = Math.max(1, config.getInt("gameplay.totem_enhance.warmup-seconds", 10));
        totemProtectFromVoid = config.getBoolean("gameplay.totem_enhance.protect-from-void", true);
        totemDisabledWorlds = config.getStringList("gameplay.totem_enhance.disabled-worlds").stream()
                .map(s -> s.toLowerCase())
                .collect(Collectors.toList());
        totemEffectRegenerationSeconds = Math.max(0, config.getInt("gameplay.totem_enhance.effects.regeneration-seconds", 45));
        totemEffectAbsorptionSeconds = Math.max(0, config.getInt("gameplay.totem_enhance.effects.absorption-seconds", 10));
        totemEffectFireResistanceSeconds = Math.max(0, config.getInt("gameplay.totem_enhance.effects.fire-resistance-seconds", 40));

        // 加载坐下玩法配置
        sitEnabled = config.getBoolean("gameplay.sit.enabled", true);
        sitAllowStairs = config.getBoolean("gameplay.sit.allow-stairs", true);
        sitAllowSlabs = config.getBoolean("gameplay.sit.allow-slabs", true);
        sitAllowCarpets = config.getBoolean("gameplay.sit.allow-carpets", false);
        sitAllowBeds = config.getBoolean("gameplay.sit.allow-beds", true);
        sitRequireEmptyHand = config.getBoolean("gameplay.sit.require-empty-hand", true);
        sitMaxRange = Math.max(1.0, config.getDouble("gameplay.sit.max-range", 4.0));
        sitRemoveOnDamage = config.getBoolean("gameplay.sit.remove-on-damage", true);

        // 加载拆解玩法配置
        scavengerEnabled = config.getBoolean("gameplay.scavenger.enabled", true);
        scavengerIngredientReturnChance = clampProbability(config.getDouble("gameplay.scavenger.ingredient-return-chance", 0.5));
        scavengerItemBreakChanceBase = clampProbability(config.getDouble("gameplay.scavenger.item-break-chance-base", 0.08));
        scavengerItemBreakChancePerEnchant = clampProbability(config.getDouble("gameplay.scavenger.item-break-chance-per-enchant", 0.02));
        scavengerItemBreakChancePerLevel = clampProbability(config.getDouble("gameplay.scavenger.item-break-chance-per-level", 0.02));
        scavengerItemBreakChanceMax = clampProbability(config.getDouble("gameplay.scavenger.item-break-chance-max", 1.0));
        scavengerEnchantFailChanceBase = clampProbability(config.getDouble("gameplay.scavenger.enchant-fail-chance-base", 0.10));
        scavengerEnchantFailChancePerLevel = clampProbability(config.getDouble("gameplay.scavenger.enchant-fail-chance-per-level", 0.10));
        scavengerEnchantFailChanceMax = clampProbability(config.getDouble("gameplay.scavenger.enchant-fail-chance-max", 0.75));
        scavengerEnchantDowngradeChance = clampProbability(config.getDouble("gameplay.scavenger.enchant-downgrade-chance", 0.5));
        scavengerExpCost = Math.max(0, config.getInt("gameplay.scavenger.exp-cost", 0));
        scavengerBlacklist = config.getStringList("gameplay.scavenger.blacklist").stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(String::toUpperCase)
                .collect(Collectors.toList());
    }

    private Material parseMaterial(String path, Material def) {
        String name = config.getString(path, def.name());
        if (name == null || name.isBlank() || name.equalsIgnoreCase("AIR")) {
            return Material.AIR;
        }
        Material material = Material.matchMaterial(name);
        return material == null ? def : material;
    }

    public void reloadConfig() {
        plugin.reloadConfig();
        loadConfig();
    }

    // 火焰弹 Getters
    public boolean isFireballEnabled() {
        return fireballEnabled;
    }

    public double getFireballSpeed() {
        return fireballSpeed;
    }

    public double getFireballDamage() {
        return fireballDamage;
    }

    public int getFireballCooldown() {
        return fireballCooldown;
    }

    /**
     * 每次发射消耗的火焰弹数量
     */
    public int getFireballConsumeAmount() {
        return fireballConsumeAmount;
    }

    public boolean isFireballPlaySound() {
        return fireballPlaySound;
    }

    public boolean isFireballShowParticles() {
        return fireballShowParticles;
    }

    /**
     * 创造模式玩家发射时是否不消耗火焰弹
     */
    public boolean isFireballCreativeInfinite() {
        return fireballCreativeInfinite;
    }

    /**
     * 冷却中是否静默（不发送提示）
     */
    public boolean isFireballSilentCooldown() {
        return fireballSilentCooldown;
    }

    /**
     * 是否取消原版右键使用事件
     */
    public boolean isFireballCancelEvent() {
        return fireballCancelEvent;
    }

    // 骑乘 Getters
    public boolean isRideEnabled() {
        return rideEnabled;
    }

    public double getRideSpeed() {
        return rideSpeed;
    }

    public double getRideJumpStrength() {
        return rideJumpStrength;
    }

    public int getRideCooldown() {
        return rideCooldown;
    }

    public boolean isRideSneakToDismount() {
        return rideSneakToDismount;
    }

    /**
     * 骑手在被骑者头上的高度偏移
     */
    public double getRideHeightOffset() {
        return rideHeightOffset;
    }

    public double getRideDismountOffsetY() {
        return rideDismountOffsetY;
    }

    public double getRideDismountOffsetZ() {
        return rideDismountOffsetZ;
    }

    /**
     * 受伤时是否强制下马
     */
    public boolean isRideDismountOnDamage() {
        return rideDismountOnDamage;
    }

    /**
     * 下马后是否恢复飞行状态
     */
    public boolean isRideRestoreFlight() {
        return rideRestoreFlight;
    }

    /**
     * 是否禁止骑乘正在下蹲的目标
     */
    public boolean isRideDisallowSneakingTarget() {
        return rideDisallowSneakingTarget;
    }

    /**
     * 骑乘/下马时是否播放音效
     */
    public boolean isRidePlaySound() {
        return ridePlaySound;
    }

    // 替死图腾 Getters
    public boolean isSubstituteTotemEnabled() {
        return substituteTotemEnabled;
    }

    /**
     * 是否启用替死图腾合成配方
     */
    public boolean isSubstituteTotemCraftingEnabled() {
        return substituteTotemCraftingRecipe;
    }

    /**
     * 是否启用攻击者普通不死图腾保护
     */
    public boolean isAttackerTotemProtectionEnabled() {
        return attackerTotemProtection;
    }

    /**
     * 是否启用君临天下金苹果功能
     */
    public boolean isEmperorAppleEnabled() {
        return emperorAppleEnabled;
    }

    /**
     * 替死图腾是否启用使用次数限制（独立于君临天下金苹果）
     */
    public boolean isSubstituteTotemUseLimitEnabled() {
        return substituteTotemUseLimitEnabled;
    }

    /**
     * 替死图腾最大使用次数
     */
    public int getSubstituteTotemMaxUses() {
        return substituteTotemMaxUses;
    }

    /**
     * 君临天下金苹果是否启用使用次数限制（独立于替死图腾）
     */
    public boolean isEmperorAppleUseLimitEnabled() {
        return emperorAppleUseLimitEnabled;
    }

    /**
     * 君临天下金苹果最大使用次数
     */
    public int getEmperorAppleMaxUses() {
        return emperorAppleMaxUses;
    }

    /**
     * 替死图腾 Lore 是否显示剩余使用次数
     */
    public boolean isSubstituteTotemShowRemainingUses() {
        return substituteTotemShowRemainingUses;
    }

    /**
     * 君临天下金苹果 Lore 是否显示剩余使用次数
     */
    public boolean isEmperorAppleShowRemainingUses() {
        return emperorAppleShowRemainingUses;
    }

    /**
     * 替死图腾反噬攻击者的延迟（ticks）
     */
    public int getTotemRetaliationDelay() {
        return totemRetaliationDelay;
    }

    /**
     * 怪物攻击时是否也会被反噬
     */
    public boolean isTotemRetaliateMonsters() {
        return totemRetaliateMonsters;
    }

    // 效果绑定 Getters
    public boolean isEffectBindEnabled() {
        return effectBindEnabled;
    }

    public int getEffectDurationTicks() {
        return effectDurationTicks;
    }

    public int getRefreshIntervalTicks() {
        return refreshIntervalTicks;
    }

    public int getRefreshThresholdTicks() {
        return refreshThresholdTicks;
    }

    /**
     * 是否检查整个背包（false 时只检查主手）
     */
    public boolean isEffectBindCheckInventory() {
        return effectBindCheckInventory;
    }

    /**
     * 应用效果时是否显示粒子
     */
    public boolean isEffectBindShowParticles() {
        return effectBindShowParticles;
    }

    /**
     * 玩家退出时是否清除其身上的绑定效果
     */
    public boolean isEffectBindClearOnQuit() {
        return effectBindClearOnQuit;
    }

    /**
     * 检查药水效果是否在黑名单中（名单内的效果即使被绑定也不生效）
     */
    public boolean isEffectBlacklisted(PotionEffectType type) {
        if (type == null) {
            return false;
        }
        String key = type.getKey().getKey().toLowerCase();
        String fullKey = type.getKey().toString().toLowerCase();
        return effectBindBlacklist.contains(key) || effectBindBlacklist.contains(fullKey);
    }

    /**
     * 获取黑名单药水效果列表
     */
    public List<String> getEffectBindBlacklist() {
        return new ArrayList<>(effectBindBlacklist);
    }

    /**
     * 是否启用药水纸合成
     */
    public boolean isPotionPaperCraftingEnabled() {
        return potionPaperCraftingEnabled;
    }

    /**
     * 是否启用药水纸铁砧附加
     */
    public boolean isPotionPaperAnvilEnabled() {
        return potionPaperAnvilEnabled;
    }

    /**
     * 药水纸附加失败率（0.0 ~ 1.0）
     */
    public double getPotionPaperApplyFailRate() {
        return potionPaperApplyFailRate;
    }

    /**
     * 装备掉耐久时绑定效果丢失概率（0.0 ~ 1.0）
     */
    public double getPotionPaperDurabilityLossRate() {
        return potionPaperDurabilityLossRate;
    }

    /**
     * 将概率值限制在 [0.0, 1.0] 范围内
     */
    private double clampProbability(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    // 贴贴玩法 Getters
    public boolean isLoveEnabled() {
        return loveEnabled;
    }

    // 头颅获取 Getters
    public boolean isHeadEnabled() {
        return headEnabled;
    }

    /**
     * 玩家之间最大距离（格）
     */
    public double getLoveMaxDistance() {
        return loveMaxDistance;
    }

    /**
     * 触发检查间隔（ticks）
     */
    public int getLoveCheckInterval() {
        return loveCheckInterval;
    }

    /**
     * 玩家需要持续靠近的时长（秒），达到后才生成爱心
     */
    public int getLoveDurationSeconds() {
        return loveDurationSeconds;
    }


    // ===== 电梯玩法 Getters =====
    public boolean isElevatorEnabled() {
        return elevatorEnabled;
    }

    public boolean isElevatorIndicator(String line) {
        if (line == null) {
            return false;
        }
        String stripped = ChatColor.stripColor(line).trim().toLowerCase();
        for (String indicator : elevatorIndicators) {
            if (ChatColor.stripColor(indicator).trim().toLowerCase().equals(stripped)) {
                return true;
            }
        }
        return false;
    }

    public long getElevatorCooldownMs() {
        return elevatorCooldownMs;
    }

    public int getElevatorMaxSearchDistance() {
        return elevatorMaxSearchDistance;
    }

    public boolean isElevatorPlaySound() {
        return elevatorPlaySound;
    }

    public boolean isElevatorShowParticles() {
        return elevatorShowParticles;
    }

    // ===== 护甲药水效果 Getters =====
    public boolean isArmorEffectsEnabled() {
        return armorEffectsEnabled;
    }

    public int getArmorEffectDurationTicks() {
        return armorEffectDurationTicks;
    }

    public int getArmorEffectRefreshIntervalTicks() {
        return armorEffectRefreshIntervalTicks;
    }

    public int getArmorEffectRefreshThresholdTicks() {
        return armorEffectRefreshThresholdTicks;
    }

    public boolean isArmorEffectShowParticles() {
        return armorEffectShowParticles;
    }

    public boolean isArmorEffectBlacklisted(PotionEffectType type) {
        return isBlacklisted(armorEffectBlacklist, type);
    }

    // ===== 鞘翅玩法 Getters =====
    public boolean isElytraEnabled() {
        return elytraEnabled;
    }

    public boolean isElytraLaunchEnabled() {
        return elytraLaunchEnabled;
    }

    public Material getElytraLaunchItem() {
        return elytraLaunchItem;
    }

    public int getElytraLaunchChargeMs() {
        return elytraLaunchChargeMs;
    }

    public double getElytraLaunchPower() {
        return elytraLaunchPower;
    }

    public boolean isElytraBoostEnabled() {
        return elytraBoostEnabled;
    }

    public Material getElytraBoostItem() {
        return elytraBoostItem;
    }

    public int getElytraBoostExpCost() {
        return elytraBoostExpCost;
    }

    public double getElytraBoostMultiplier() {
        return elytraBoostMultiplier;
    }

    public double getElytraSuperBoostMultiplier() {
        return elytraSuperBoostMultiplier;
    }

    public double getElytraMaxSpeed() {
        return elytraMaxSpeed;
    }

    public boolean isElytraConsumeItem() {
        return elytraConsumeItem;
    }

    public boolean isElytraShowSpeedActionbar() {
        return elytraShowSpeedActionbar;
    }

    public int getElytraSpeedActionbarIntervalTicks() {
        return elytraSpeedActionbarIntervalTicks;
    }

    // ===== 睡觉加速 Getters =====
    public boolean isSleepSpeedupEnabled() {
        return sleepSpeedupEnabled;
    }

    public boolean isSleepSpeedupWorld(String worldName) {
        if (sleepSpeedupWorlds.isEmpty()) {
            return true;
        }
        return sleepSpeedupWorlds.contains(worldName.toLowerCase());
    }

    public boolean isSleepSpeedupOnlyDuringNight() {
        return sleepSpeedupOnlyDuringNight;
    }

    public int getSleepSpeedupNightStartsAt() {
        return sleepSpeedupNightStartsAt;
    }

    public int getSleepSpeedupRequiredSleepers(int totalPlayers) {
        if (totalPlayers <= 0) {
            return 1;
        }
        String raw = sleepSpeedupMinSleepers == null ? "1" : sleepSpeedupMinSleepers.trim();
        try {
            if (raw.endsWith("%")) {
                double percent = Double.parseDouble(raw.substring(0, raw.length() - 1));
                return Math.max(1, (int) Math.ceil(totalPlayers * percent / 100.0));
            }
            return Math.max(1, Integer.parseInt(raw));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    public int getSleepSpeedupBaseSpeed() {
        return sleepSpeedupBaseSpeed;
    }

    public int getSleepSpeedupMinSpeed() {
        return sleepSpeedupMinSpeed;
    }

    public boolean isSleepSpeedupInform() {
        return sleepSpeedupInform;
    }

    public int getSleepSpeedupInformDelaySeconds() {
        return sleepSpeedupInformDelaySeconds;
    }

    // ===== 图腾增强 Getters =====
    public boolean isTotemEnhanceEnabled() {
        return totemEnhanceEnabled;
    }

    public boolean isTotemRemoveFromInventory() {
        return totemRemoveFromInventory;
    }

    public boolean isTotemRequirePermission() {
        return totemRequirePermission;
    }

    public int getTotemCooldownSeconds() {
        return totemCooldownSeconds;
    }

    public boolean isTotemWarmupEnabled() {
        return totemWarmupEnabled;
    }

    public int getTotemWarmupSeconds() {
        return totemWarmupSeconds;
    }

    public boolean isTotemProtectFromVoid() {
        return totemProtectFromVoid;
    }

    public boolean isTotemEnhanceWorldDisabled(String worldName) {
        return totemDisabledWorlds.contains(worldName.toLowerCase());
    }

    public int getTotemEffectRegenerationSeconds() {
        return totemEffectRegenerationSeconds;
    }

    public int getTotemEffectAbsorptionSeconds() {
        return totemEffectAbsorptionSeconds;
    }

    public int getTotemEffectFireResistanceSeconds() {
        return totemEffectFireResistanceSeconds;
    }

    // ===== 坐下玩法 Getters =====
    public boolean isSitEnabled() {
        return sitEnabled;
    }

    public boolean isSitAllowStairs() {
        return sitAllowStairs;
    }

    public boolean isSitAllowSlabs() {
        return sitAllowSlabs;
    }

    public boolean isSitAllowCarpets() {
        return sitAllowCarpets;
    }

    public boolean isSitAllowBeds() {
        return sitAllowBeds;
    }

    public boolean isSitRequireEmptyHand() {
        return sitRequireEmptyHand;
    }

    public double getSitMaxRange() {
        return sitMaxRange;
    }

    public boolean isSitRemoveOnDamage() {
        return sitRemoveOnDamage;
    }

    // ===== 拆解玩法 Getters =====
    public boolean isScavengerEnabled() {
        return scavengerEnabled;
    }

    public double getScavengerIngredientReturnChance() {
        return scavengerIngredientReturnChance;
    }

    public double getScavengerItemBreakChanceBase() {
        return scavengerItemBreakChanceBase;
    }

    public double getScavengerItemBreakChancePerEnchant() {
        return scavengerItemBreakChancePerEnchant;
    }

    public double getScavengerItemBreakChancePerLevel() {
        return scavengerItemBreakChancePerLevel;
    }

    public double getScavengerItemBreakChanceMax() {
        return scavengerItemBreakChanceMax;
    }

    public double getScavengerEnchantFailChanceBase() {
        return scavengerEnchantFailChanceBase;
    }

    public double getScavengerEnchantFailChancePerLevel() {
        return scavengerEnchantFailChancePerLevel;
    }

    public double getScavengerEnchantFailChanceMax() {
        return scavengerEnchantFailChanceMax;
    }

    public double getScavengerEnchantDowngradeChance() {
        return scavengerEnchantDowngradeChance;
    }

    public int getScavengerExpCost() {
        return scavengerExpCost;
    }

    public boolean isScavengerBlacklisted(Material material) {
        return material != null && scavengerBlacklist.contains(material.name());
    }

    private boolean isBlacklisted(List<String> blacklist, PotionEffectType type) {
        if (type == null) {
            return false;
        }
        String key = type.getKey().getKey().toLowerCase();
        String fullKey = type.getKey().toString().toLowerCase();
        return blacklist.contains(key) || blacklist.contains(fullKey);
    }

    /**
     * 获取插件日志记录器
     */
    public java.util.logging.Logger getPluginLogger() {
        return plugin.getLogger();
    }
}