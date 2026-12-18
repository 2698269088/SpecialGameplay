package top.mcocet.specialGameplay.listeners;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 电梯告示牌玩法
 *
 * 告示牌第一行写入配置中的关键词（如 [Elevator] / [电梯]），
 * 右键时在同一 X/Z 列的垂直方向寻找最近的下一个电梯告示牌并安全传送。
 * 普通右键向上，蹲下右键向下。
 */
public class ElevatorListener implements Listener {

    private final ConfigManager configManager;
    private final Map<UUID, Long> cooldownMap = new ConcurrentHashMap<>();

    public ElevatorListener() {
        this.configManager = SpecialGameplay.getInstance().getConfigManager();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!configManager.isElevatorEnabled()) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block clicked = event.getClickedBlock();
        if (clicked == null || !(clicked.getState() instanceof Sign sign)) {
            return;
        }

        String firstLine = sign.getSide(Side.FRONT).getLine(0);
        if (!configManager.isElevatorIndicator(firstLine)) {
            return;
        }

        Player player = event.getPlayer();
        if (!player.hasPermission("specialgameplay.elevator.use")) {
            return;
        }

        long now = System.currentTimeMillis();
        Long lastUse = cooldownMap.get(player.getUniqueId());
        if (lastUse != null && now - lastUse < configManager.getElevatorCooldownMs()) {
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);

        boolean up = !player.isSneaking();
        Block targetSign = findTargetSign(clicked, up);
        if (targetSign == null) {
            player.sendActionBar(ChatColor.RED + (up ? "上方" : "下方") + "没有找到电梯告示牌");
            return;
        }

        Location destination = findSafeLocation(targetSign, player);
        if (destination == null) {
            player.sendActionBar(ChatColor.RED + "目标位置不安全");
            return;
        }

        cooldownMap.put(player.getUniqueId(), now);

        Location from = player.getLocation().clone();
        if (configManager.isElevatorPlaySound()) {
            player.getWorld().playSound(from, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f);
        }
        if (configManager.isElevatorShowParticles()) {
            player.getWorld().spawnParticle(Particle.PORTAL, from.clone().add(0, 1.0, 0),
                    30, 0.3, 0.5, 0.3, 0.1);
            player.getWorld().spawnParticle(Particle.PORTAL, destination.clone().add(0, 1.0, 0),
                    30, 0.3, 0.5, 0.3, 0.1);
        }

        player.teleportAsync(destination).thenAccept(success -> {
            if (success && configManager.isElevatorPlaySound()) {
                destination.getWorld().playSound(destination, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.2f);
            }
        });
    }

    /**
     * 在同一 X/Z 列向上或向下寻找最近的电梯告示牌
     */
    private Block findTargetSign(Block clicked, boolean up) {
        World world = clicked.getWorld();
        int x = clicked.getX();
        int z = clicked.getZ();
        int startY = clicked.getY() + (up ? 1 : -1);
        int maxDistance = configManager.getElevatorMaxSearchDistance();
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight() - 1;

        int y = startY;
        int steps = 0;
        while (y >= minY && y <= maxY && steps < maxDistance) {
            Block block = world.getBlockAt(x, y, z);
            if (block.getState() instanceof Sign sign) {
                String line = sign.getSide(Side.FRONT).getLine(0);
                if (configManager.isElevatorIndicator(line)) {
                    return block;
                }
            }
            y += up ? 1 : -1;
            steps++;
        }
        return null;
    }

    /**
     * 在目标告示牌附近寻找可站立的位置（脚部与头部可通行，下方有实体方块）
     */
    private Location findSafeLocation(Block signBlock, Player player) {
        World world = signBlock.getWorld();
        int baseX = signBlock.getX();
        int baseY = signBlock.getY();
        int baseZ = signBlock.getZ();

        int[][] horizontalOffsets = new int[][]{
                {0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}
        };

        // 若为墙上的告示牌，优先尝试告示牌朝向的前方一格
        if (signBlock.getBlockData() instanceof WallSign wallSign) {
            int fx = wallSign.getFacing().getModX();
            int fz = wallSign.getFacing().getModZ();
            horizontalOffsets = new int[][]{
                    {0, 0}, {fx, fz}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}
            };
        }

        for (int[] offset : horizontalOffsets) {
            int x = baseX + offset[0];
            int z = baseZ + offset[1];
            for (int dy : new int[]{0, 1, -1}) {
                int feetY = baseY + dy;
                if (feetY <= world.getMinHeight() + 1 || feetY >= world.getMaxHeight() - 1) {
                    continue;
                }
                Block feet = world.getBlockAt(x, feetY, z);
                Block head = world.getBlockAt(x, feetY + 1, z);
                Block below = world.getBlockAt(x, feetY - 1, z);
                if (isPassable(feet) && isPassable(head) && !isPassable(below) && !below.isLiquid()) {
                    Location loc = new Location(world, x + 0.5, feetY, z + 0.5,
                            player.getLocation().getYaw(), player.getLocation().getPitch());
                    return loc;
                }
            }
        }
        return null;
    }

    private boolean isPassable(Block block) {
        Material type = block.getType();
        if (type == Material.LAVA || type == Material.FIRE || type == Material.SOUL_FIRE
                || type == Material.SWEET_BERRY_BUSH || type == Material.CACTUS) {
            return false;
        }
        return !type.isSolid();
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        cooldownMap.remove(event.getPlayer().getUniqueId());
    }
}
