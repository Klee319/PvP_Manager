package com.github.pvpmanager.manager;

import com.github.pvpmanager.model.PvPSession;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.*;
import com.sk89q.worldedit.function.operation.ForwardExtentCopy;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.session.ClipboardHolder;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.logging.Logger;

public class TerrainManager {
    private final Plugin plugin;
    private final Logger logger;
    private final File schematicsDir;

    public TerrainManager(Plugin plugin, Logger logger) {
        this.plugin = plugin;
        this.logger = logger;
        this.schematicsDir = new File(plugin.getDataFolder(), "schematics");
        if (!schematicsDir.exists()) {
            schematicsDir.mkdirs();
        }
    }

    public boolean saveRegion(PvPSession session, RegionManager regionMgr) {
        if (session.regionIds().isEmpty() || session.worldName() == null) return false;
        World world = Bukkit.getWorld(session.worldName());
        if (world == null) return false;

        BlockVector3 globalMin = null;
        BlockVector3 globalMax = null;

        for (String regionId : session.regionIds()) {
            BlockVector3[] bounds = regionMgr.getRegionBounds(world, regionId);
            if (bounds == null) continue;
            if (globalMin == null) {
                globalMin = bounds[0];
                globalMax = bounds[1];
            } else {
                globalMin = globalMin.getMinimum(bounds[0]);
                globalMax = globalMax.getMaximum(bounds[1]);
            }
        }

        if (globalMin == null) return false;

        try {
            com.sk89q.worldedit.world.World weWorld = BukkitAdapter.adapt(world);
            CuboidRegion cuboid = new CuboidRegion(weWorld, globalMin, globalMax);
            BlockArrayClipboard clipboard = new BlockArrayClipboard(cuboid);

            try (EditSession editSession = WorldEdit.getInstance().newEditSession(weWorld)) {
                ForwardExtentCopy copy = new ForwardExtentCopy(
                    editSession, cuboid, clipboard, globalMin);
                copy.setCopyingEntities(false);
                Operations.complete(copy);
            }

            File schematicFile = new File(schematicsDir, session.id() + ".schem");
            try (ClipboardWriter writer = BuiltInClipboardFormat.SPONGE_V3_SCHEMATIC
                    .getWriter(new FileOutputStream(schematicFile))) {
                writer.write(clipboard);
            }
            logger.info("Saved terrain for session " + session.id());
            return true;
        } catch (Exception e) {
            logger.warning("Failed to save terrain for " + session.id() + ": " + e.getMessage());
            return false;
        }
    }

    public boolean restoreRegion(PvPSession session) {
        File schematicFile = new File(schematicsDir, session.id() + ".schem");
        if (!schematicFile.exists()) return false;
        if (session.worldName() == null) return false;

        World world = Bukkit.getWorld(session.worldName());
        if (world == null) return false;

        try {
            ClipboardFormat format = ClipboardFormats.findByFile(schematicFile);
            if (format == null) return false;

            Clipboard clipboard;
            try (ClipboardReader reader = format.getReader(new FileInputStream(schematicFile))) {
                clipboard = reader.read();
            }

            com.sk89q.worldedit.world.World weWorld = BukkitAdapter.adapt(world);
            try (EditSession editSession = WorldEdit.getInstance().newEditSession(weWorld)) {
                var op = new ClipboardHolder(clipboard)
                    .createPaste(editSession)
                    .to(clipboard.getOrigin())
                    .ignoreAirBlocks(false)
                    .build();
                Operations.complete(op);
            }
            logger.info("Restored terrain for session " + session.id());
            return true;
        } catch (Exception e) {
            logger.warning("Failed to restore terrain for " + session.id() + ": " + e.getMessage());
            return false;
        }
    }

    public boolean hasSchematic(String sessionId) {
        return new File(schematicsDir, sessionId + ".schem").exists();
    }
}
