package top.mcocet.specialGameplay.config;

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

    /**
     * 获取插件日志记录器
     */
    public java.util.logging.Logger getPluginLogger() {
        return plugin.getLogger();
    }
}