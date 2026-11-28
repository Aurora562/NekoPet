package com.NekoPet.module;

import com.NekoPet.LangManager;
import com.NekoPet.Main;
import com.NekoPet.Memory.Memory;
import com.NekoPet.Memory.SaveItem;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static com.NekoPet.Main.*;
import static com.NekoPet.NekoUtil.*;

public class WelcomeModule implements NekoModule, Listener {
    @Override
    public void onEnable(Main plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info(LangManager.get("log_module_welcome_started"));
    }

    @Override
    public void onDisable(Main plugin) {
        plugin.getLogger().info(LangManager.get("log_module_welcome_stopped"));
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!welcome || neko == null || ai == null) return;

        if (Bukkit.getOnlinePlayers().size() == 1) {
            Bukkit.getScheduler().runTaskLater(Main.getInstance(), () -> {
                loadNeko();
            }, 5L);
        }

        Player player = event.getPlayer();
        String playerName = player.getName();
        // 首次进入服务器
        if (!player.hasPlayedBefore()) {
            neko.AffinityMAP.putIfAbsent(playerName, 0);

            ai.chatAsync(LangManager.get("prompt_first_join", "player", playerName, "info", neko.info))
                    .thenAccept(reply -> {
                        if (reply == null || reply.isBlank()) return;
                        Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                            player.sendMessage(Component.text(LangManager.get("chat_prefix", "neko", neko.name) + reply.trim()));
                        });
                    })
                    .exceptionally(ex -> {
                        ex.printStackTrace();
                        return null;
                    });
            return;
        }

        // 回归玩家
        neko.AffinityMAP.putIfAbsent(playerName, 0);

        String today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/M/d"));
        List<SaveItem> todayItems = Memory.query(today);
        List<SaveItem> recentSave = getSaveItems(todayItems, playerName, 10);
        List<String> recentVague = getVagueItems(playerName, 10);

        StringBuilder memoryText = new StringBuilder();
        memoryText.append(LangManager.get("mem_recent_header")).append("\n");
        for (SaveItem item : recentSave) {
            memoryText.append(LangManager.get("mem_line",
                    "time", item.time(),
                    "player", item.player(),
                    "msg", item.message(),
                    "neko", neko.name,
                    "reply", item.reply())).append("\n");
        }
        memoryText.append(LangManager.get("mem_vague_header")).append("\n");
        for (String v : recentVague) {
            memoryText.append(v).append("\n");
        }

        String memorySection = memoryText.length() > 20
                ? LangManager.get("prompt_memory_section", "memory", memoryText.toString())
                : "";
        if(thinking)
            Bukkit.getConsoleSender().sendMessage(LangManager.get("debug_memory", "content", memoryText.toString()));

        ai.chatAsync(LangManager.get("prompt_rejoin", "player", playerName, "info", neko.info, "memory", memorySection))
                .thenAccept(reply -> {
                    if (reply == null || reply.isBlank()) return;
                    Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                        player.sendMessage(Component.text(LangManager.get("chat_prefix", "neko", neko.name) + reply.trim()));
                    });
                })
                .exceptionally(ex -> {
                    ex.printStackTrace();
                    return null;
                });
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (Bukkit.getOnlinePlayers().isEmpty()) {
            Bukkit.getScheduler().runTaskLater(Main.getInstance(), () -> {
                saveNeko();
            }, 20L);
        }
    }
}