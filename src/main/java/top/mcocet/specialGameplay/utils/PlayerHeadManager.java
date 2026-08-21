package top.mcocet.specialGameplay.utils;

import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

/**
 * 玩家头颅管理器
 *
 * 提供创建玩家头颅物品的工具方法：
 * - 在线玩家：直接使用其完整资料（含皮肤）
 * - 离线玩家：通过 OwningPlayer 异步解析皮肤
 */
public final class PlayerHeadManager {

    private PlayerHeadManager() {
    }

    /**
     * 创建指定玩家的头颅物品
     *
     * @param owner 头颅所属玩家（在线或离线）
     * @return 玩家头颅物品
     */
    @SuppressWarnings("deprecation")
    public static ItemStack createPlayerHead(OfflinePlayer owner) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        if (meta == null) {
            return head;
        }

        if (owner instanceof Player onlinePlayer) {
            // 在线玩家：直接使用其完整资料（含皮肤纹理）
            meta.setPlayerProfile(onlinePlayer.getPlayerProfile());
        } else {
            // 离线玩家：异步解析皮肤（Paper 会自动在后台获取）
            meta.setOwningPlayer(owner);
        }

        head.setItemMeta(meta);
        return head;
    }
}
