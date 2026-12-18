package top.mcocet.specialGameplay.listeners;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;
import top.mcocet.specialGameplay.SpecialGameplay;
import top.mcocet.specialGameplay.config.ConfigManager;

import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 坐下玩法（台阶/半砖/地毯）
 *
 * 右键指定的半砖或台阶时生成隐形盔甲架作为座位，把玩家挂载上去；
 * 按下潜行键起身，受伤、破坏座位方块、传送或退出时自动清理。
 */
public class SitListener implements Listener {

    private static final String SEAT_META = "specialgameplay_seat";
    // 1.21 盔甲架作为乘客时的座位高度修正
    private static final double SEAT_Y_OFFSET = -1.4;
    private static final double CARPET_Y_OFFSET = -1.8;
    private static final double BED_Y_OFFSET = -1.35;

    private record Seat(UUID standId, Location chairBlock, String chairKey, Location standUpLoc) {
    }

    private final SpecialGameplay plugin;
    private final ConfigManager configManager;

    private final Map<UUID, Seat> seatsByPlayer = new ConcurrentHashMap<>();
    private final Map<String, UUID> playersByChair = new ConcurrentHashMap<>();
    private final Set<UUID> seatEntities = ConcurrentHashMap.newKeySet();
    // 坐下时仍按着潜行键的玩家，需要先松开潜行才能起身
    private final Set<UUID> waitForSneakRelease = ConcurrentHashMap.newKeySet();

    public SitListener() {
        this.plugin = SpecialGameplay.getInstance();
        this.configManager = plugin.getConfigManager();
    }

    private String blockKey(Block block) {
        return block.getWorld().getName() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    /**
     * 座位唯一 Key；床的两半共享同一个床头 Key，避免同一张床出现两个座位
     */
    private String chairKey(Block block) {
        BlockData data = block.getBlockData();
        if (data instanceof Bed bed) {
            Block head = bed.getPart() == Bed.Part.HEAD
                    ? block
                    : block.getRelative(bed.getFacing());
            return "bed:" + blockKey(head);
        }
        return blockKey(block);
    }

    /**
     * 获取床的另一半（床头/床尾）
     */
    private Block getBedOtherHalf(Block block, Bed bed) {
        if (bed.getPart() == Bed.Part.HEAD) {
            return block.getRelative(bed.getFacing().getOppositeFace());
        }
        return block.getRelative(bed.getFacing());
    }

    private boolean isValidBed(Block block, Bed bed) {
        if (!configManager.isSitAllowBeds()) {
            return false;
        }
        Block other = getBedOtherHalf(block, bed);
        if (!(other.getBlockData() instanceof Bed otherBed) || otherBed.getPart() == bed.getPart()) {
            return false;
        }
        Block above = block.getRelative(BlockFace.UP);
        return !above.getType().isSolid() && !above.isLiquid();
    }

    private boolean isValidChair(Block block) {
        BlockData data = block.getBlockData();
        if (data instanceof Waterlogged waterlogged && waterlogged.isWaterlogged()) {
            return false;
        }
        boolean valid = false;
        if (data instanceof Bed bed) {
            return isValidBed(block, bed);
        } else if (data instanceof Slab slab) {
            valid = configManager.isSitAllowSlabs() && slab.getType() == Slab.Type.BOTTOM;
        } else if (data instanceof Stairs stairs) {
            valid = configManager.isSitAllowStairs() && stairs.getHalf() == Bisected.Half.BOTTOM;
        } else if (block.getType().name().endsWith("_CARPET")) {
            valid = configManager.isSitAllowCarpets();
        }
        if (!valid) {
            return false;
        }
        // 上方需要有空间
        Block above = block.getRelative(BlockFace.UP);
        return !above.getType().isSolid() && !above.isLiquid();
    }

    private float faceToYaw(BlockFace face) {
        return switch (face) {
            case SOUTH -> 0f;
            case WEST -> 90f;
            case NORTH -> 180f;
            case EAST -> -90f;
            default -> 0f;
        };
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!configManager.isSitEnabled()) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null) {
            return;
        }
        Player player = event.getPlayer();
        if (player.isGliding() || player.isInsideVehicle()) {
            return;
        }
        if (!player.hasPermission("specialgameplay.sit.use")) {
            return;
        }
        boolean isBed = block.getBlockData() instanceof Bed;
        if (isBed) {
            // 床：必须潜行右键才能坐下，普通右键保留睡觉功能
            if (!player.isSneaking()) {
                return;
            }
        } else if (player.isSneaking()) {
            return;
        }
        if (configManager.isSitRequireEmptyHand()) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand != null && !hand.getType().isAir()) {
                return;
            }
        }
        if (!isValidChair(block)) {
            return;
        }

        Location center = block.getLocation().clone().add(0.5, 0.5, 0.5);
        double maxRange = configManager.getSitMaxRange();
        if (player.getLocation().distanceSquared(center) > maxRange * maxRange) {
            return;
        }

        event.setCancelled(true);
        sit(player, block);
    }

    private void sit(Player player, Block block) {
        if (seatsByPlayer.containsKey(player.getUniqueId())) {
            return;
        }
        String key = chairKey(block);
        UUID existing = playersByChair.get(key);
        if (existing != null) {
            if (seatsByPlayer.containsKey(existing)) {
                player.sendActionBar(ChatColor.RED + "这里已经有人坐了");
                return;
            }
            playersByChair.remove(key, existing);
        }

        BlockData blockData = block.getBlockData();
        boolean carpet = block.getType().name().endsWith("_CARPET");
        boolean bed = blockData instanceof Bed;
        double yOffset = bed ? BED_Y_OFFSET : (carpet ? CARPET_Y_OFFSET : SEAT_Y_OFFSET);
        Location standLoc = block.getLocation().clone().add(0.5, yOffset, 0.5);
        if (bed) {
            // 坐姿朝向床尾方向（与床头朝向相反）
            standLoc.setYaw(faceToYaw(((Bed) blockData).getFacing().getOppositeFace()));
        } else {
            standLoc.setYaw(player.getLocation().getYaw());
        }
        standLoc.setPitch(0f);

        World world = block.getWorld();
        ArmorStand stand = world.spawn(standLoc, ArmorStand.class);
        stand.setVisible(false);
        stand.setGravity(false);
        stand.setBasePlate(false);
        stand.setInvulnerable(true);
        stand.setCollidable(false);
        stand.setSmall(false);
        stand.setSilent(true);
        stand.setCustomNameVisible(false);
        stand.setRemoveWhenFarAway(false);
        stand.setMetadata(SEAT_META, new FixedMetadataValue(plugin, true));

        if (player.isSneaking()) {
            // 潜行右键床坐下时客户端仍按着潜行键，需忽略期间的自动下马
            waitForSneakRelease.add(player.getUniqueId());
        }
        if (!stand.addPassenger(player)) {
            waitForSneakRelease.remove(player.getUniqueId());
            stand.remove();
            player.sendActionBar(ChatColor.RED + "无法坐下，请稍后再试");
            return;
        }

        Location standUpLoc = block.getLocation().clone().add(0.5, 1.0, 0.5);
        standUpLoc.setYaw(player.getLocation().getYaw());
        standUpLoc.setPitch(player.getLocation().getPitch());

        Seat seat = new Seat(stand.getUniqueId(), block.getLocation().clone(), key, standUpLoc);
        seatsByPlayer.put(player.getUniqueId(), seat);
        playersByChair.put(key, player.getUniqueId());
        seatEntities.add(stand.getUniqueId());
        player.sendActionBar(ChatColor.GREEN + "已坐下，按下潜行键起身");
    }

    private boolean isSeatEntity(Entity entity) {
        return entity != null && (seatEntities.contains(entity.getUniqueId()) || entity.hasMetadata(SEAT_META));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        UUID uuid = player.getUniqueId();
        Seat seat = seatsByPlayer.get(uuid);
        if (seat == null) {
            return;
        }
        if (waitForSneakRelease.contains(uuid)) {
            // 仍在潜行中：阻止坐下瞬间自动下马
            if (event.isCancellable()) {
                event.setCancelled(true);
            } else {
                // 不可取消时下一 tick 重新挂载
                player.getScheduler().run(plugin, task -> {
                    if (player.isOnline() && seatsByPlayer.containsKey(uuid) && waitForSneakRelease.contains(uuid)) {
                        Entity stand = Bukkit.getEntity(seat.standId());
                        if (stand != null) {
                            stand.addPassenger(player);
                        }
                    }
                }, null);
            }
            return;
        }
        if (!(event.getDismounted() instanceof ArmorStand)
                || !event.getDismounted().getUniqueId().equals(seat.standId())) {
            return;
        }
        removeMaps(player.getUniqueId(), seat);
        // 下一 tick 移除盔甲架并让玩家站回方块上方
        player.getScheduler().run(plugin, task -> {
            removeStandEntity(seat);
            if (player.isOnline()) {
                teleportToStandUp(player, seat);
            }
        }, null);
    }

    @EventHandler
    public void onPlayerToggleSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking() && seatsByPlayer.containsKey(event.getPlayer().getUniqueId())) {
            waitForSneakRelease.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerInteractAtEntity(PlayerInteractAtEntityEvent event) {
        if (isSeatEntity(event.getRightClicked())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (!configManager.isSitEnabled() || !configManager.isSitRemoveOnDamage()) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (seatsByPlayer.containsKey(player.getUniqueId())) {
            removeSit(player, true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        // 床的任意一半使用统一的 chairKey，破坏床头或床尾都会清理座位
        String key = chairKey(event.getBlock());
        UUID playerId = playersByChair.get(key);
        if (playerId == null) {
            return;
        }
        Seat seat = seatsByPlayer.get(playerId);
        if (seat == null) {
            playersByChair.remove(key);
            return;
        }
        Player player = Bukkit.getPlayer(playerId);
        removeSitById(playerId, player, true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (seatsByPlayer.containsKey(player.getUniqueId())) {
            removeSit(player, false);
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (seatsByPlayer.containsKey(player.getUniqueId())) {
            removeSit(player, false);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (seatsByPlayer.containsKey(player.getUniqueId())) {
            removeSit(player, false);
        }
    }

    private void removeSit(Player player, boolean teleport) {
        removeSitById(player.getUniqueId(), player, teleport);
    }

    private void removeSitById(UUID playerId, Player player, boolean teleport) {
        Seat seat = seatsByPlayer.get(playerId);
        if (seat == null) {
            return;
        }
        removeMaps(playerId, seat);
        removeStandEntity(seat);
        if (teleport && player != null && player.isOnline()) {
            teleportToStandUp(player, seat);
        }
    }

    private void removeMaps(UUID playerId, Seat seat) {
        seatsByPlayer.remove(playerId);
        playersByChair.remove(seat.chairKey(), playerId);
        seatEntities.remove(seat.standId());
        waitForSneakRelease.remove(playerId);
    }

    private void removeStandEntity(Seat seat) {
        Entity entity = Bukkit.getEntity(seat.standId());
        if (entity != null) {
            entity.eject();
            entity.remove();
        }
    }

    private void teleportToStandUp(Player player, Seat seat) {
        Location destination = seat.standUpLoc().clone();
        destination.setYaw(player.getLocation().getYaw());
        destination.setPitch(player.getLocation().getPitch());
        player.teleportAsync(destination);
    }

    /**
     * 插件禁用时清理所有座位
     */
    public void cleanupAll() {
        for (UUID playerId : new ArrayList<>(seatsByPlayer.keySet())) {
            Player player = Bukkit.getPlayer(playerId);
            removeSitById(playerId, player, false);
        }
    }
}
