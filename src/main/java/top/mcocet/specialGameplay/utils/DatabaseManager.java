package top.mcocet.specialGameplay.utils;

import org.bukkit.plugin.java.JavaPlugin;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

/**
 * 数据库管理器 - 处理物品使用次数的存储和管理
 *
 * 移植自原版 SubstituteTotem 插件的 DatabaseManager：
 * - 使用 SQLite 数据库（依赖 Paper 服务端内置的 sqlite-jdbc 驱动）
 * - 数据库文件位于 plugins/SpecialGameplay/data.db
 * - items 表记录每个物品的唯一ID、类型、最大/剩余使用次数
 */
public class DatabaseManager {

    public enum ItemType {
        SUBSTITUTE_TOTEM,
        EMPEROR_APPLE
    }

    private static DatabaseManager instance;
    private Connection connection;
    private final JavaPlugin plugin;

    // Folia 多线程环境下 SQLite 连接访问需同步，防止并发写导致锁竞争/SQLITE_BUSY
    private final Object dbLock = new Object();

    private DatabaseManager(JavaPlugin plugin) {
        this.plugin = plugin;
        connect();
        createTables();
    }

    /**
     * 初始化单例（插件启用时调用一次）
     */
    public static DatabaseManager init(JavaPlugin plugin) {
        if (instance == null) {
            instance = new DatabaseManager(plugin);
        }
        return instance;
    }

    /**
     * 获取单例
     */
    public static DatabaseManager getInstance() {
        return instance;
    }

    /**
     * 连接到SQLite数据库
     */
    private void connect() {
        try {
            // 确保数据文件夹存在
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }

            // SQLite 数据库文件路径
            String path = plugin.getDataFolder().getPath() + "/data.db";
            connection = DriverManager.getConnection("jdbc:sqlite:" + path);
            plugin.getLogger().info("SQLite 数据库连接成功！");
        } catch (SQLException e) {
            plugin.getLogger().severe("数据库连接失败: " + e.getMessage());
        }
    }

    /**
     * 创建数据库表
     */
    private void createTables() {
        if (connection == null) {
            plugin.getLogger().severe("数据库未连接，跳过建表！");
            return;
        }
        String createItemsTable = """
            CREATE TABLE IF NOT EXISTS items (
                item_id TEXT PRIMARY KEY,
                item_type TEXT NOT NULL,
                max_uses INTEGER NOT NULL,
                remaining_uses INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
            """;

        try (Statement stmt = connection.createStatement()) {
            stmt.execute(createItemsTable);
            plugin.getLogger().info("数据库表创建成功！");
        } catch (SQLException e) {
            plugin.getLogger().severe("创建表失败: " + e.getMessage());
        }
    }

    private boolean isConnected() {
        return connection != null;
    }

    /**
     * 生成唯一物品ID
     */
    public String generateItemId(ItemType type) {
        String prefix = type == ItemType.SUBSTITUTE_TOTEM ? "ST" : "GA";
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * 注册物品到数据库（如果已存在则忽略）
     */
    public void ensureRegistered(String itemId, ItemType type, int maxUses) {
        String sql = "INSERT OR IGNORE INTO items (item_id, item_type, max_uses, remaining_uses, created_at) VALUES (?, ?, ?, ?, ?)";

        synchronized (dbLock) {
            if (!isConnected()) {
                return;
            }
            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                pstmt.setString(1, itemId);
                pstmt.setString(2, type.name());
                pstmt.setInt(3, maxUses);
                pstmt.setInt(4, maxUses);
                pstmt.setLong(5, System.currentTimeMillis());
                pstmt.executeUpdate();
            } catch (SQLException e) {
                plugin.getLogger().severe("注册物品失败: " + e.getMessage());
            }
        }
    }

    /**
     * 注册物品到数据库
     */
    public void registerItem(String itemId, ItemType type, int maxUses) {
        ensureRegistered(itemId, type, maxUses);
    }

    /**
     * 检查物品是否有效（还有使用次数）
     */
    public boolean isValidItem(String itemId) {
        String sql = "SELECT remaining_uses FROM items WHERE item_id = ?";

        synchronized (dbLock) {
            if (!isConnected()) {
                return false;
            }
            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                pstmt.setString(1, itemId);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        return rs.getInt("remaining_uses") > 0;
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().severe("检查物品有效性失败: " + e.getMessage());
            }
        }

        return false;
    }

    /**
     * 使用物品（减少使用次数）
     * @return 是否使用成功
     */
    public boolean useItem(String itemId) {
        String updateSql = "UPDATE items SET remaining_uses = remaining_uses - 1 WHERE item_id = ? AND remaining_uses > 0";

        synchronized (dbLock) {
            if (!isConnected()) {
                return false;
            }
            try (PreparedStatement pstmt = connection.prepareStatement(updateSql)) {
                pstmt.setString(1, itemId);
                return pstmt.executeUpdate() > 0;
            } catch (SQLException e) {
                plugin.getLogger().severe("使用物品失败: " + e.getMessage());
                return false;
            }
        }
    }

    /**
     * 获取物品剩余使用次数
     */
    public int getRemainingUses(String itemId) {
        String sql = "SELECT remaining_uses FROM items WHERE item_id = ?";

        synchronized (dbLock) {
            if (!isConnected()) {
                return 0;
            }
            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                pstmt.setString(1, itemId);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        return rs.getInt("remaining_uses");
                    }
                }
            } catch (SQLException e) {
                plugin.getLogger().severe("获取剩余使用次数失败: " + e.getMessage());
            }
        }

        return 0;
    }

    /**
     * 关闭数据库连接
     */
    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
                plugin.getLogger().info("数据库连接已关闭！");
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("关闭数据库连接失败: " + e.getMessage());
        } finally {
            connection = null;
            // 置空单例，允许插件重新启用（onDisable -> onEnable）时重建连接
            instance = null;
        }
    }
}
