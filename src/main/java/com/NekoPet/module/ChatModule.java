package com.NekoPet.module;

import com.NekoPet.LangManager;
import com.NekoPet.Main;
import com.NekoPet.Memory.Memory;
import com.NekoPet.Memory.SaveItem;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;


import static com.NekoPet.Main.*;
import static com.NekoPet.NekoUtil.*;
import static org.bukkit.Bukkit.getServer;

public class ChatModule implements NekoModule, Listener {
    @Override
    public void onEnable(Main plugin){
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info(LangManager.get("log_module_chat_started"));
    }
    @Override
    public void onDisable(Main plugin) {
        plugin.getLogger().info(LangManager.get("log_module_chat_stopped"));
    }

    private final AtomicInteger COUNT = new AtomicInteger(0);
    private static final int ORDER_NUM = 5;
    @EventHandler
    public void onPlayerChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());

        if (neko == null) return;
        if (message.startsWith("@" + neko.name)) {
            NekoAsk(player, message);
            if (COUNT.incrementAndGet() >= ORDER_NUM) {
                COUNT.set(0);
                Bukkit.getScheduler().runTask(Main.getInstance(), ChatModule::orderItem);
            }
            Bukkit.getConsoleSender().sendMessage("§a[COUNT] "+COUNT);
        }

    }

    public void NekoAsk(Player player, String message) {
        if (neko == null || ai == null) {
            Main.getInstance().getLogger().warning(LangManager.get("log_nekoask_not_ready"));
            return;
        }
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(Main.getInstance(), () -> NekoAsk(player, message));
            return;
        }

        if (!Memory.isRemote() && Memory.memoryYML == null) {
            Main.getInstance().getLogger().warning(LangManager.get("log_nekoask_memory_not_ready"));
            return;
        }

        String playerName = player.getName();

        StringBuilder saveText = new StringBuilder();
        String today = LocalDate.now()
                .format(DateTimeFormatter.ofPattern("yyyy/M/d"));
        List<SaveItem> todayItems = Memory.query(today);

        //Save
        List<SaveItem> playerItems = getSaveItems(todayItems, playerName,20);
        for (SaveItem item : playerItems) {
            saveText.append(LangManager.get("mem_line",
                    "time", item.time(),
                    "player", item.player(),
                    "msg", item.message(),
                    "neko", neko.name,
                    "reply", item.reply())).append("\n");
        }

        //Vague
        StringBuilder vagueText = new StringBuilder();

        List<String> playerVague = getVagueItems(playerName,15);
        for (String v : playerVague) {
            vagueText.append(v).append("\n");
        }

        String memory_text = LangManager.get("mem_recent_header") + "\n" + saveText
                + LangManager.get("mem_vague_header") + "\n" + vagueText;
        if(thinking)
            Bukkit.getConsoleSender().sendMessage(LangManager.get("debug_memory", "content", memory_text));


        // 提取记忆
        ai.chatAsync(LangManager.get("prompt_memory_extract",
                        "player", playerName,
                        "msg", message,
                        "memory", memory_text))
                .thenAccept(memoryReply -> {

                    String memorySummary = (memoryReply == null || memoryReply.isBlank())
                            ? LangManager.get("mem_no_special")
                            : memoryReply;

                    if(thinking)
                        Bukkit.getConsoleSender().sendMessage(LangManager.get("debug_memory_system", "content", memoryReply));

                    ai.chatAsync(LangManager.get("prompt_reply",
                                    "player", playerName,
                                    "msg", message,
                                    "name", neko.name,
                                    "info", neko.info,
                                    "items", getItemList(),
                                    "memory", memorySummary))
                            .thenAccept(reply -> {
                                Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                                    if (reply == null || reply.isBlank()) {
                                        Bukkit.getConsoleSender().sendMessage(LangManager.get("chat_ai_empty", "neko", neko.name));
                                        return;
                                    }
                                    getServer().broadcast(Component.text(LangManager.get("chat_prefix", "neko", neko.name) + reply));

                                    if_affinity(player, message, reply);

                                    giveItem(player, message, reply);


                                });
                            })
                            .exceptionally(ex -> {
                                ex.printStackTrace();
                                Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                                    Main.getInstance().getLogger().warning(LangManager.get("chat_ai_failed", "neko", neko.name));
                                });
                                return null;
                            });
                })
                .exceptionally(ex -> {
                    ex.printStackTrace();
                    Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                        getServer().broadcast(Component.text(LangManager.get("chat_memory_failed", "neko", neko.name)));
                    });
                    return null;
                });
    }

    void if_affinity(Player player,String msg,String rep){
        ai.chatAsync(LangManager.get("prompt_affinity", "msg", msg, "rep", rep))
                .thenAccept(reply -> {
                    Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                        int aff=0;
                        if(!reply.isEmpty())
                            if(reply.trim().equals("1")){
                                aff=1;
                                neko.lookAtPlayer(player);
                            }else if(reply.trim().equals("0")){
                                aff=0;
                            }else if(reply.trim().equals("-1")){
                                aff=-1;
                            }
                        if(neko.AffinityMAP.containsKey(player.getName())){
                            Integer currentObj = neko.AffinityMAP.get(player.getName());
                            int current = (currentObj == null) ? 0 : currentObj;
                            neko.AffinityMAP.put(player.getName(), current + aff);
                            Memory.add(player.getName(), msg, rep, aff);
                        }else{
                            neko.AffinityMAP.put(player.getName(),0);
                            Memory.add(player.getName(), msg, rep, 0);
                        }
                        Bukkit.getConsoleSender().sendMessage(LangManager.get("debug_affinity", "content", "[" + player.getName() + "]" + reply));

                    });
                })
                .exceptionally(ex -> {
                    Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                        getServer().broadcast(Component.text(LangManager.get("affinity_failed")));
                    });
                    return null;
                });
    }
    void giveItem(Player player, String msg, String rep) {
        if (Main.neko == null ) return;

        ai.chatAsync(LangManager.get("prompt_item",
                        "msg", msg,
                        "rep", rep,
                        "items", getItemList(),
                        "aff", String.valueOf(neko.AffinityMAP.get(player.getName()))))
                .thenAccept(reply -> {
                    Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                        if (reply == null || reply.isBlank()) return;

                        if (!reply.trim().toUpperCase().startsWith("N")) {
                            int num;
                            try {
                                num=Integer.parseInt(reply.trim());
                            } catch (NumberFormatException e) {
                                Main.getInstance().getLogger().info(LangManager.get("log_ai_invalid_reply", "reply", ""));
                                return;
                            }
                            if(thinking)
                                Bukkit.getConsoleSender().sendMessage(LangManager.get("debug_item", "content", "[" + player.getName() + "]" + reply));

                            ItemStack item=null;
                            if(num==0){
                                if(neko.item0!=null&&neko.item0.getType()!= Material.AIR) {
                                    item = neko.item0.clone();
                                    neko.item0.setAmount(neko.item0.getAmount()-1);
                                    if(neko.item0.getAmount()<=0) neko.item0=null;
                                }
                            }
                            else if(num==1){
                                if(neko.item1!=null&&neko.item1.getType()!= Material.AIR) {
                                    item = neko.item1.clone();
                                    neko.item1.setAmount(neko.item1.getAmount()-1);
                                    if(neko.item1.getAmount()<=0) neko.item1=null;
                                }
                            }else if(num==2){
                                if(neko.item2!=null&&neko.item2.getType()!= Material.AIR) {
                                    item = neko.item2.clone();
                                    neko.item2.setAmount(neko.item2.getAmount()-1);
                                    if(neko.item2.getAmount()<=0) neko.item2=null;
                                }
                            }else{
                                Main.getInstance().getLogger().info(LangManager.get("log_ai_invalid_reply", "reply", ""));
                                return;
                            }
                            if (item != null) {
                                item.setAmount(1);
                            }else{
                                return;
                            }

                            Main.neko.updateMouthItem();
                            neko.followPlayer(player,7000);
                            Memory.add(player.getName(), LangManager.get("mem_item_identified"), LangManager.get("mem_item_given", "item", item.getType().name()), 0);

                            dropItem(item,player);

                            Main.saveNeko();
                        }
                    });
                })
                .exceptionally(ex -> {
                    ex.printStackTrace();
                    return null;
                });
    }

    public static void orderItem() {
        if (Main.neko == null || Main.ai == null) return;

        StringBuilder saveText = new StringBuilder();
        String today = LocalDate.now()
                .format(DateTimeFormatter.ofPattern("yyyy/M/d"));
        List<SaveItem> todayItems = Memory.query(today);
        //Save
        List<SaveItem> playerItems = getSaveItems(todayItems, null ,ORDER_NUM);
        for (SaveItem item : playerItems) {
            saveText.append(LangManager.get("mem_line",
                    "time", item.time(),
                    "player", item.player(),
                    "msg", item.message(),
                    "neko", neko.name,
                    "reply", item.reply())).append("\n");
        }

        //Vague
        StringBuilder vagueText = new StringBuilder();

        List<String> playerVague = getVagueItems(null,5);
        for (String v : playerVague) {
            vagueText.append(v).append("\n");
        }

        String memory_text = LangManager.get("mem_recent_header") + "\n" + saveText
                + LangManager.get("mem_vague_header") + "\n" + vagueText;
        if(thinking)
            Bukkit.getConsoleSender().sendMessage(LangManager.get("debug_memory", "content", memory_text));

        ai.chatAsync(LangManager.get("prompt_order", "save", saveText.toString(), "items", getItemList()))
                .thenAccept(reply -> {
                    Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                        if (reply == null || reply.isBlank()) return;
                        String cleaned = reply.trim().toUpperCase();

                        if(thinking) Bukkit.getConsoleSender().sendMessage(LangManager.get("debug_item_order", "content", reply));

                        if (cleaned.equals("N")) {
                            if (neko.item0 != null && neko.item0.getType() != Material.AIR) {
                                dropItem(neko.item0, null);
                                neko.item0 = null;
                            }
                        }
                        else {
                            int num;
                            try {
                                num = Integer.parseInt(cleaned);
                            } catch (NumberFormatException e) {
                                Main.getInstance().getLogger().info(LangManager.get("log_ai_invalid_reply", "reply", reply));
                                return;
                            }
                            ItemStack MItem;
                            if(num==0) return;
                            if(num==1){
                                if (neko.item1 == null || neko.item1.getType() == Material.AIR) {
                                    return;
                                }

                                if (neko.item0 != null && neko.item0.getType() != Material.AIR
                                        && neko.item0.isSimilar(neko.item1)) {
                                    return;
                                }

                                MItem = neko.item1.clone();
                                MItem.setAmount(1);

                                if (neko.item0 != null && neko.item0.getType() != Material.AIR) {
                                    ItemStack oldMouth = neko.item0.clone();

                                    if (neko.item2 == null || neko.item2.getType() == Material.AIR) {
                                        neko.item2 = oldMouth;
                                    } else if (neko.item2.isSimilar(oldMouth)) {
                                        int space = neko.item2.getMaxStackSize() - neko.item2.getAmount();
                                        if (space >= oldMouth.getAmount()) {
                                            neko.item2.setAmount(neko.item2.getAmount() + oldMouth.getAmount());
                                        } else {
                                            int putNum = oldMouth.getAmount() - space;
                                            neko.item2.setAmount(neko.item2.getMaxStackSize());
                                            oldMouth.setAmount(putNum);
                                            dropItem(oldMouth, null);
                                        }
                                    } else {
                                        dropItem(oldMouth, null);
                                    }
                                }

                                neko.item0 = MItem;

                                neko.item1.setAmount(neko.item1.getAmount() - 1);
                                if (neko.item1.getAmount() <= 0) {
                                    neko.item1 = null;
                                }
                            }
                            else if(num==2){
                                if (neko.item2 == null || neko.item2.getType() == Material.AIR) {
                                    return;
                                }

                                if (neko.item0 != null && neko.item0.getType() != Material.AIR
                                        && neko.item0.isSimilar(neko.item2)) {
                                    return;
                                }

                                MItem = neko.item2.clone();
                                MItem.setAmount(1);

                                if (neko.item0 != null && neko.item0.getType() != Material.AIR) {
                                    ItemStack oldMouth = neko.item0.clone();

                                    if (neko.item1 == null || neko.item1.getType() == Material.AIR) {
                                        neko.item1 = oldMouth;
                                    } else if (neko.item1.isSimilar(oldMouth)) {
                                        int space = neko.item1.getMaxStackSize() - neko.item1.getAmount();
                                        if (space >= oldMouth.getAmount()) {
                                            neko.item1.setAmount(neko.item1.getAmount() + oldMouth.getAmount());
                                        } else {
                                            int putNum = oldMouth.getAmount() - space;
                                            neko.item1.setAmount(neko.item1.getMaxStackSize());
                                            oldMouth.setAmount(putNum);
                                            dropItem(oldMouth, null);
                                        }
                                    } else {
                                        dropItem(oldMouth, null);
                                    }
                                }

                                neko.item0 = MItem;

                                neko.item2.setAmount(neko.item2.getAmount() - 1);
                                if (neko.item2.getAmount() <= 0) {
                                    neko.item2 = null;
                                }
                            }
                            else {
                                Main.getInstance().getLogger().info(LangManager.get("log_ai_invalid_number", "num", String.valueOf(num)));
                            }
                        }
                        neko.updateMouthItem();
                        Main.saveNeko();
                    });
                })
                .exceptionally(ex -> {
                    ex.printStackTrace();
                    return null;
                });
    }
}
