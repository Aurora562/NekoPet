package com.NekoPet.module;

import com.NekoPet.LangManager;
import com.NekoPet.Main;
import io.papermc.paper.event.entity.EntityMoveEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

import static com.NekoPet.Main.neko;

public class MoveModule implements NekoModule, Listener {
    @Override
    public void onEnable(Main plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info(LangManager.get("log_module_move_started"));
    }

    @Override
    public void onDisable(Main plugin) {
        plugin.getLogger().info(LangManager.get("log_module_move_stopped"));
    }

    // 人形态（Player 假人）
    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        if (neko == null || neko.entity == null) return;
        if (!event.getPlayer().getUniqueId().equals(neko.entity.getUniqueId())) return;
        if (event.getFrom().getChunk().equals(event.getTo().getChunk())) return;

        neko.updateChunkTicket(Main.getInstance());
    }

    // 猫形态（LivingEntity）
    @EventHandler
    public void onEntityMove(EntityMoveEvent event) {
        if (neko == null || neko.entity == null) return;
        if (!event.getEntity().getUniqueId().equals(neko.entity.getUniqueId())) return;
        if (event.getFrom().getChunk().equals(event.getTo().getChunk())) return;

        neko.updateChunkTicket(Main.getInstance());
    }
}