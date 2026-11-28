package com.NekoPet.module;

import com.NekoPet.LangManager;
import com.NekoPet.Main;
import com.NekoPet.Memory.Memory;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.NekoPet.Main.neko;


public class FeedModule implements NekoModule, Listener {

    private final Map<UUID, Long> feedCooldown = new HashMap<>();
    private static final long FEED_COOLDOWN_MS = 15_000L; // 15 秒冷却

    @Override
    public void onEnable(Main plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info(LangManager.get("log_module_feed_started"));
    }

    @Override
    public void onDisable(Main plugin) {
        feedCooldown.clear();
        plugin.getLogger().info(LangManager.get("log_module_feed_stopped"));
    }

    @EventHandler
    public void onFeedNeko(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (neko == null || neko.entity == null) return;
        if (!event.getRightClicked().equals(neko.entity)) return;

        Player player = event.getPlayer();
        ItemStack itemInHand = player.getInventory().getItemInMainHand();

        if (!isFish(itemInHand.getType())) return;
        event.setCancelled(true);

        long now = System.currentTimeMillis();
        long lastFeed = feedCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - lastFeed < FEED_COOLDOWN_MS) {
            long remainSec = (FEED_COOLDOWN_MS - (now - lastFeed)) / 1000 + 1;
            player.sendMessage(Component.text(LangManager.get("feed_cooldown", "sec", String.valueOf(remainSec))));

            return;
        }
        Memory.add(player.getName(), LangManager.get("mem_feed_player", "player", player.getName()), LangManager.get("mem_feed_reply"), 2);

        if (player.getGameMode() != GameMode.CREATIVE) {
            itemInHand.setAmount(itemInHand.getAmount() - 1);
        }
        event.setCancelled(true);


        int addAffinity = 2;
        int current = neko.AffinityMAP.getOrDefault(player.getName(), 0);
        int newAffinity = current + addAffinity;
        neko.AffinityMAP.put(player.getName(), newAffinity);

        // 特效
        Location loc = neko.entity.getLocation().add(0, 1, 0);
        player.getWorld().spawnParticle(Particle.HEART, loc, 5, 0.3, 0.3, 0.3, 0.1);
        player.getWorld().playSound(loc, Sound.ENTITY_CAT_PURR, 1.0f, 1.0f);

        player.sendMessage(Component.text(LangManager.get("feed_thanks", "neko", neko.name, "aff", String.valueOf(addAffinity), "total", String.valueOf(newAffinity))));

        feedCooldown.put(player.getUniqueId(), now);

        Main.saveNeko();
        neko.followPlayer(player,3500);
    }


    private boolean isFish(Material material) {
        return material == Material.COD ||
                material == Material.SALMON ||
                material == Material.TROPICAL_FISH ||
                material == Material.PUFFERFISH ||
                material == Material.COOKED_COD ||
                material == Material.COOKED_SALMON;
    }
}