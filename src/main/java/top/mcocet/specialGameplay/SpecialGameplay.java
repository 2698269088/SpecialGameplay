package top.mcocet.specialGameplay;

import org.bukkit.plugin.java.JavaPlugin;
import top.mcocet.specialGameplay.commands.CommandHandler;
import top.mcocet.specialGameplay.commands.HeadCommand;
import top.mcocet.specialGameplay.config.ConfigManager;
import top.mcocet.specialGameplay.listeners.ArmorEffectListener;
import top.mcocet.specialGameplay.listeners.EffectListener;
import top.mcocet.specialGameplay.listeners.ElevatorListener;
import top.mcocet.specialGameplay.listeners.ElytraListener;
import top.mcocet.specialGameplay.listeners.EmperorAppleListener;
import top.mcocet.specialGameplay.listeners.FireballLaunchListener;
import top.mcocet.specialGameplay.listeners.LoveListener;
import top.mcocet.specialGameplay.listeners.PotionPaperListener;
import top.mcocet.specialGameplay.listeners.RideListener;
import top.mcocet.specialGameplay.listeners.ScavengerListener;
import top.mcocet.specialGameplay.listeners.SitListener;
import top.mcocet.specialGameplay.listeners.SleepSpeedupListener;
import top.mcocet.specialGameplay.listeners.TotemEnhanceListener;
import top.mcocet.specialGameplay.listeners.TotemListener;
import top.mcocet.specialGameplay.utils.DatabaseManager;
import top.mcocet.specialGameplay.utils.EmperorAppleManager;
import top.mcocet.specialGameplay.utils.PotionPaperManager;
import top.mcocet.specialGameplay.utils.RideManager;
import top.mcocet.specialGameplay.utils.SubstituteTotemManager;

public final class SpecialGameplay extends JavaPlugin {

    private static SpecialGameplay instance;
    private ConfigManager configManager;
    private EffectListener effectListener;
    private LoveListener loveListener;
    private SubstituteTotemManager substituteTotemManager;
    private EmperorAppleManager emperorAppleManager;
    private ArmorEffectListener armorEffectListener;
    private SleepSpeedupListener sleepSpeedupListener;
    private ScavengerListener scavengerListener;
    private SitListener sitListener;

    @Override
    public void onEnable() {
        instance = this;

        // 初始化配置
        configManager = new ConfigManager(this);
        configManager.loadConfig();

        // 初始化数据库管理器（替死图腾与君临天下金苹果共用 data.db）
        DatabaseManager.init(this);

        // 初始化替死图腾管理器
        substituteTotemManager = SubstituteTotemManager.init(this);

        // 初始化君临天下金苹果管理器
        emperorAppleManager = EmperorAppleManager.init(this);

        // 注册监听器
        getServer().getPluginManager().registerEvents(new FireballLaunchListener(), this);
        getServer().getPluginManager().registerEvents(new RideListener(), this);
        getServer().getPluginManager().registerEvents(new TotemListener(), this);
        getServer().getPluginManager().registerEvents(new EmperorAppleListener(), this);

        // 注册效果绑定监听器并启动检查任务
        effectListener = new EffectListener();
        getServer().getPluginManager().registerEvents(effectListener, this);
        if (configManager.isEffectBindEnabled()) {
            effectListener.startTasksForExistingPlayers();
        }

        // 初始化药水纸管理器并注册监听器
        PotionPaperManager.init(this);
        getServer().getPluginManager().registerEvents(new PotionPaperListener(), this);

        // 初始化贴贴玩法并启动检查任务
        loveListener = new LoveListener();
        if (configManager.isLoveEnabled()) {
            loveListener.startTasks();
        }

        // 注册电梯告示牌、鞘翅、图腾增强与拆解台监听器
        getServer().getPluginManager().registerEvents(new ElevatorListener(), this);
        getServer().getPluginManager().registerEvents(new ElytraListener(), this);
        getServer().getPluginManager().registerEvents(new TotemEnhanceListener(), this);
        scavengerListener = new ScavengerListener();
        getServer().getPluginManager().registerEvents(scavengerListener, this);
        sitListener = new SitListener();
        getServer().getPluginManager().registerEvents(sitListener, this);

        // 初始化护甲药水效果并启动检查任务
        armorEffectListener = new ArmorEffectListener();
        getServer().getPluginManager().registerEvents(armorEffectListener, this);
        if (configManager.isArmorEffectsEnabled()) {
            armorEffectListener.startTasks();
        }

        // 初始化睡觉加速玩法并启动任务
        sleepSpeedupListener = new SleepSpeedupListener();
        getServer().getPluginManager().registerEvents(sleepSpeedupListener, this);
        if (configManager.isSleepSpeedupEnabled()) {
            sleepSpeedupListener.startTasks();
        }

        // 注册统一主命令（所有玩法子命令均由 CommandHandler 处理）
        CommandHandler commandHandler = new CommandHandler(this);
        getCommand("specialgameplay").setExecutor(commandHandler);
        getCommand("specialgameplay").setTabCompleter(commandHandler);

        // 注册 /head 独立命令（玩家获取自己的头颅）
        getCommand("head").setExecutor(new HeadCommand());

        // 同步替死图腾合成配方
        syncSubstituteTotemRecipe();

        getLogger().info("SpecialGameplay 插件已启用！");
        getLogger().info("当前版本: " + getDescription().getVersion());
        getLogger().info("火焰弹玩法: " + (configManager.isFireballEnabled() ? "启用" : "禁用"));
        getLogger().info("骑乘玩法: " + (configManager.isRideEnabled() ? "启用" : "禁用"));
        getLogger().info("替死图腾玩法: " + (configManager.isSubstituteTotemEnabled() ? "启用" : "禁用"));
        getLogger().info("君临天下金苹果玩法: " + (configManager.isEmperorAppleEnabled() ? "启用" : "禁用"));
        getLogger().info("效果绑定玩法: " + (configManager.isEffectBindEnabled() ? "启用" : "禁用"));
        getLogger().info("药水纸玩法: " + ((configManager.isPotionPaperCraftingEnabled() || configManager.isPotionPaperAnvilEnabled()) ? "启用" : "禁用"));
        getLogger().info("贴贴玩法: " + (configManager.isLoveEnabled() ? "启用" : "禁用"));
        getLogger().info("头颅获取玩法: " + (configManager.isHeadEnabled() ? "启用" : "禁用"));
        getLogger().info("电梯告示牌玩法: " + (configManager.isElevatorEnabled() ? "启用" : "禁用"));
        getLogger().info("护甲药水效果玩法: " + (configManager.isArmorEffectsEnabled() ? "启用" : "禁用"));
        getLogger().info("鞘翅玩法: " + (configManager.isElytraEnabled() ? "启用" : "禁用"));
        getLogger().info("睡觉加速玩法: " + (configManager.isSleepSpeedupEnabled() ? "启用" : "禁用"));
        getLogger().info("图腾增强玩法: " + (configManager.isTotemEnhanceEnabled() ? "启用" : "禁用"));
        getLogger().info("拆解台玩法: " + (configManager.isScavengerEnabled() ? "启用" : "禁用"));
        getLogger().info("坐下玩法: " + (configManager.isSitEnabled() ? "启用" : "禁用"));
    }

    @Override
    public void onDisable() {
        // 停止定时任务
        if (effectListener != null) {
            effectListener.stopAllTasks();
        }
        if (loveListener != null) {
            loveListener.stopTasks();
        }
        if (armorEffectListener != null) {
            armorEffectListener.stopAllTasks();
        }
        if (sleepSpeedupListener != null) {
            sleepSpeedupListener.stopAllTasks();
        }
        if (sitListener != null) {
            sitListener.cleanupAll();
        }

        // 注销配方并重置管理器单例，避免持有已关闭的数据库连接
        SubstituteTotemManager totemManager = SubstituteTotemManager.getInstance();
        if (totemManager != null) {
            totemManager.unregisterRecipe();
        }
        SubstituteTotemManager.reset();
        EmperorAppleManager.reset();
        PotionPaperManager.reset();

        // 关闭共享数据库连接（由插件主类统一管理生命周期，不依附于任何单一玩法）
        DatabaseManager db = DatabaseManager.getInstance();
        if (db != null) {
            db.close();
        }
        getLogger().info("SpecialGameplay 插件已禁用！");
    }

    /**
     * 根据当前配置注册或注销替死图腾合成配方
     */
    public void syncSubstituteTotemRecipe() {
        SubstituteTotemManager totemManager = SubstituteTotemManager.getInstance();
        if (totemManager == null) {
            return;
        }
        if (configManager.isSubstituteTotemEnabled() && configManager.isSubstituteTotemCraftingEnabled()) {
            totemManager.registerRecipe();
        } else {
            totemManager.unregisterRecipe();
        }
    }

    public static SpecialGameplay getInstance() {
        return instance;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public EffectListener getEffectListener() {
        return effectListener;
    }

    public LoveListener getLoveListener() {
        return loveListener;
    }

    public ArmorEffectListener getArmorEffectListener() {
        return armorEffectListener;
    }

    public SleepSpeedupListener getSleepSpeedupListener() {
        return sleepSpeedupListener;
    }

    public ScavengerListener getScavengerListener() {
        return scavengerListener;
    }

    public SitListener getSitListener() {
        return sitListener;
    }
}