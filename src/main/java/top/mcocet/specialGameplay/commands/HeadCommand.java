package top.mcocet.specialGameplay.commands;

import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.utils.PlayerHeadManager;

/**
 * /head 命令处理器
 *
 * 玩家执行 /head 获取自己的头颅。
 * 管理员获取他人头颅请使用 /sg head <玩家名>。
 */
public class HeadCommand implements CommandExecutor {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "该命令只能由玩家执行！");
            return true;
        }

        if (!player.hasPermission("specialgameplay.head")) {
            player.sendMessage(ChatColor.RED + "你没有权限获取自己的头颅！");
            return true;
        }

        // 检查头颅获取玩法是否启用
        if (!SpecialGameplay.getInstance().getConfigManager().isHeadEnabled()) {
            player.sendMessage(ChatColor.RED + "头颅获取玩法已被禁用！");
            return true;
        }

        ItemStack head = PlayerHeadManager.createPlayerHead(player);
        java.util.Map<Integer, ItemStack> leftover = player.getInventory().addItem(head);
        for (ItemStack item : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), item);
        }
        player.sendMessage(ChatColor.GREEN + "已获得你的头颅！");
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
        return true;
    }
}
