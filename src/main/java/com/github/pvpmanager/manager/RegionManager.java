package com.github.pvpmanager.manager;

import com.github.pvpmanager.model.PvPSession;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
// WorldGuard RegionManager accessed via fully-qualified name to avoid clash
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.logging.Logger;

public class RegionManager {
    private final Logger logger;

    public RegionManager(Logger logger) {
        this.logger = logger;
    }

    public boolean regionExists(World world, String regionId) {
        var mgr = getRegionManager(world);
        if (mgr == null) return false;
        return mgr.hasRegion(regionId);
    }

    public boolean isInRegion(Player player, PvPSession session) {
        return isLocationInRegion(player.getLocation(), session);
    }

    public boolean isLocationInRegion(Location location, PvPSession session) {
        if (session.regionIds().isEmpty()) return false;
        if (location == null || location.getWorld() == null) return false;
        var mgr = getRegionManager(location.getWorld());
        if (mgr == null) return false;

        BlockVector3 pos = BukkitAdapter.asBlockVector(location);
        for (String regionId : session.regionIds()) {
            ProtectedRegion region = mgr.getRegion(regionId);
            if (region != null && region.contains(pos)) return true;
        }
        return false;
    }

    public List<Player> getPlayersInRegion(PvPSession session) {
        List<Player> inRegion = new ArrayList<>();
        World world = session.worldName() != null ? Bukkit.getWorld(session.worldName()) : null;
        if (world == null || session.regionIds().isEmpty()) return inRegion;

        var mgr = getRegionManager(world);
        if (mgr == null) return inRegion;

        for (Player player : world.getPlayers()) {
            BlockVector3 pos = BukkitAdapter.asBlockVector(player.getLocation());
            for (String regionId : session.regionIds()) {
                ProtectedRegion region = mgr.getRegion(regionId);
                if (region != null && region.contains(pos)) {
                    inRegion.add(player);
                    break;
                }
            }
        }
        return inRegion;
    }

    public List<Player> getNonMembers(PvPSession session) {
        List<Player> nonMembers = new ArrayList<>();
        Set<UUID> allMembers = new HashSet<>();
        for (var team : session.teams().values()) {
            allMembers.addAll(team.members());
        }

        for (Player p : getPlayersInRegion(session)) {
            if (!p.isOp() && !allMembers.contains(p.getUniqueId())) {
                nonMembers.add(p);
            }
        }
        return nonMembers;
    }

    public Location getRegionCenter(World world, String regionId) {
        var mgr = getRegionManager(world);
        if (mgr == null) return null;
        ProtectedRegion region = mgr.getRegion(regionId);
        if (region == null) return null;
        BlockVector3 min = region.getMinimumPoint();
        BlockVector3 max = region.getMaximumPoint();
        return new Location(world,
            (min.x() + max.x()) / 2.0,
            (min.y() + max.y()) / 2.0,
            (min.z() + max.z()) / 2.0);
    }

    public BlockVector3[] getRegionBounds(World world, String regionId) {
        var mgr = getRegionManager(world);
        if (mgr == null) return null;
        ProtectedRegion region = mgr.getRegion(regionId);
        if (region == null) return null;
        return new BlockVector3[]{ region.getMinimumPoint(), region.getMaximumPoint() };
    }

    private com.sk89q.worldguard.protection.managers.RegionManager getRegionManager(World world) {
        RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
        return container.get(BukkitAdapter.adapt(world));
    }
}
