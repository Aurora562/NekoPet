package com.NekoPet;

import com.NekoPet.Memory.Memory;
import com.NekoPet.Memory.SaveItem;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.*;

import static com.NekoPet.Main.neko;
import static com.NekoPet.Main.pack;

public class NekoUtil {
    public static String getItemList() {
        if (!pack) return LangManager.get("pack_disabled");
        return LangManager.get("item_list", "items",
                describe(0, neko.item0) + " " + describe(1, neko.item1) + " " + describe(2, neko.item2));
    }
    private static String describe(int slot, ItemStack s) {
        if (s == null || s.getType() == Material.AIR) {
            return LangManager.get("slot_empty", "slot", String.valueOf(slot));
        }
        return "[" + slot + ":" + s.getType().name() + "_" + s.getAmount() + "]";
    }
    public static String nameOf(ItemStack s){
        return (s == null || s.getType() == Material.AIR) ? LangManager.get("empty") : s.getType().name();
    }

    public static List<SaveItem> getSaveItems(List<SaveItem> todayItems, String playerName, int limit) {
        List<SaveItem> playerItems = new ArrayList<>();
        if (todayItems == null || todayItems.isEmpty()) return playerItems;

        for (SaveItem item : todayItems) {
            if (item == null) continue;

            // playerName 为 null：提取所有玩家
            if (playerName == null) {
                playerItems.add(item);
                continue;
            }

            boolean isSelf = playerName.equals(item.player());
            boolean mentioned = !isSelf && item.message() != null && item.message().contains(playerName);

            if (isSelf || mentioned) {
                playerItems.add(item);
            }
        }

        if (limit > 0 && playerItems.size() > limit) {
            playerItems = playerItems.subList(playerItems.size() - limit, playerItems.size());
        }
        return playerItems;
    }
    public static List<String> getVagueItems(String playerName, int limit) {
        List<String> result = new ArrayList<>();
        Map<String, Map<String, List<String>>> allVague = Memory.getVague();
        if (allVague == null || allVague.isEmpty()) return result;

        // timeKey 按字典序排，取“最近”的时间段
        List<String> sortedKeys = new ArrayList<>(allVague.keySet());
        sortedKeys.sort(Comparator.naturalOrder());

        for (String timeKey : sortedKeys) {
            Map<String, List<String>> playerMap = allVague.get(timeKey);
            if (playerMap == null || playerMap.isEmpty()) continue;

            if (playerName == null) {
                // 提取所有玩家
                for (List<String> list : playerMap.values()) {
                    if (list == null) continue;
                    for (String content : list) {
                        if (content == null || content.isBlank()) continue;
                        result.add("[" + timeKey + "] " + content);
                    }
                }
            } else {
                // 只取指定玩家
                List<String> list = playerMap.get(playerName);
                if (list == null || list.isEmpty()) continue;
                for (String content : list) {
                    if (content == null || content.isBlank()) continue;
                    result.add("[" + timeKey + "] " + content);
                }
            }
        }

        if (limit > 0 && result.size() > limit) {
            result = result.subList(result.size() - limit, result.size());
        }
        return result;
    }

    public static void dropItem(ItemStack item, Player player) {
        if (neko == null || neko.entity == null || !neko.entity.isValid()) return;

        Location nekoLoc = neko.entity.getLocation();
        Item drop = neko.entity.getWorld().dropItemNaturally(
                nekoLoc.clone().add(0, 1, 0),
                item
        );
        drop.setPickupDelay(10);
        drop.setCanMobPickup(false);

        if (player != null) {
            drop.setVelocity(player.getLocation().toVector()
                    .subtract(nekoLoc.toVector())
                    .normalize().multiply(0.2).setY(0.1));
        } else {
            // 没玩家：朝猫娘后方扔
            Vector backward = nekoLoc.getDirection().clone()
                    .multiply(-1)
                    .setY(0)
                    .normalize()
                    .multiply(0.2)
                    .setY(0.1);
            drop.setVelocity(backward);
        }

        // 消息只发一次，且只在有玩家时发
        if (player != null) {
            player.sendMessage(Component.text(LangManager.get("drop_message", "neko", neko.name, "item", nameOf(item))));
        }
    }

    public static int getPluginChunkTicketCount(Plugin plugin) {
        int total = 0;
        for (World world : Bukkit.getWorlds()) {
            Map<Plugin, Collection<Chunk>> tickets = world.getPluginChunkTickets();
            if (tickets == null) continue;
            Collection<Chunk> chunks = tickets.get(plugin);
            if (chunks != null) {
                total += chunks.size();
            }
        }
        return total;
    }

}
