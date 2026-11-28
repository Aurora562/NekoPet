package com.NekoPet.module;

import com.NekoPet.LangManager;
import com.NekoPet.Main;
import com.NekoPet.Memory.Memory;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.UUID;

import static com.NekoPet.Main.neko;
import static com.NekoPet.Main.saveNeko;
import static com.NekoPet.NekoUtil.dropItem;

public class PickupModule implements NekoModule, Listener {
    private BukkitTask humanPickupTask;

    @Override
    public void onEnable(Main plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);

        humanPickupTask = Bukkit.getScheduler().runTaskTimer(plugin, this::humanPickupTick, 20L, 10L);

        plugin.getLogger().info(LangManager.get("log_module_pickup_started"));
    }

    @Override
    public void onDisable(Main plugin) {
        if (humanPickupTask != null) {
            humanPickupTask.cancel();
            humanPickupTask = null;
        }
        plugin.getLogger().info(LangManager.get("log_module_pickup_stopped"));
    }

    /**
     * 人形态捡物：每 10 tick 扫一次 NPC 附近 1.5 格内的掉落物。
     * 猫形态不走这里（猫形态有原生 EntityPickupItemEvent）。
     */
    private void humanPickupTick() {
        if (neko == null || !neko.form || !neko.isEntityUsable()) return;

        for (org.bukkit.entity.Entity e : neko.entity.getNearbyEntities(1.5, 1.5, 1.5)) {
            if (!(e instanceof Item item)) continue;
            if (item.isDead() || !item.isValid()) continue;
            if (item.getPickupDelay() > 0) continue;
            if (!item.canMobPickup()) continue;

            ItemStack stack = item.getItemStack().clone();

            String ownerName = null;
            UUID thrower = item.getThrower();
            if (thrower != null) {
                Player owner = Bukkit.getPlayer(thrower);
                if (owner != null && owner.isOnline()) ownerName = owner.getName();
            }

            item.remove();
            storeInBag(stack, ownerName);
        }
    }

    @EventHandler
    public void onNekoPickup(EntityPickupItemEvent event) {
        if (neko == null || neko.entity == null) return;
        if (!event.getEntity().equals(neko.entity)) return;

        ItemStack picked = event.getItem().getItemStack().clone();

        String ownerName = null;
        UUID thrower = event.getItem().getThrower();
        if (thrower != null) {
            Player owner = Bukkit.getPlayer(thrower);
            neko.lookAtPlayer(owner);
            if (owner != null && owner.isOnline()) {
                ownerName = owner.getName();
            }
        }

        event.setCancelled(true);
        event.getItem().remove();

        storeInBag(picked, ownerName);

    }

    /** 嘴巴 item0：上限 1，且必须空槽才能放；返回剩余 */
    private void storeInBag(ItemStack picked, String ownerName) {
        if (picked == null || picked.getAmount() <= 0) return;

        ItemStack originalType = picked.clone();   // 仅用于 finishPickup 取 getType()
        boolean storedAny = false;

        // 1. item1
        ItemStack after1 = storeIntoSlot1(picked);
        if (after1 == null) {
            storedAny = true;              // 全部放完
            finishPickup(originalType, ownerName);
            return;
        }
        if (after1.getAmount() < picked.getAmount()) storedAny = true;  // 有部分被放入
        picked = after1;

        // 2. item2
        ItemStack after2 = storeIntoSlot2(picked);
        if (after2 == null) {
            storedAny = true;
            finishPickup(originalType, ownerName);
            return;
        }
        if (after2.getAmount() < picked.getAmount()) storedAny = true;
        picked = after2;

        // 3. 嘴巴 item0（上限 1）
        ItemStack afterMouth = storeIntoMouth(picked);
        if (afterMouth == null) {
            storedAny = true;
            finishPickup(originalType, ownerName);
            return;
        }
        if (afterMouth.getAmount() < picked.getAmount()) storedAny = true;
        picked = afterMouth;

        // 4. 剩余丢出
        dropItem(picked, null);

        // 只要放进去过任何一批，就报告一次（不重复）
        if (storedAny) {
            finishPickup(originalType, ownerName);
        }
    }
    /** item1：空槽放入 / 同物品堆叠到上限；返回剩余，null 表示已放完 */
    private ItemStack storeIntoSlot1(ItemStack picked) {
        if (picked == null || picked.getAmount() <= 0) return null;

        if (neko.item1 == null) {
            int put = Math.min(picked.getAmount(), picked.getMaxStackSize());
            ItemStack toPut = picked.clone();
            toPut.setAmount(put);
            neko.item1 = toPut;

            int remain = picked.getAmount() - put;
            if (remain <= 0) return null;
            ItemStack rest = picked.clone();
            rest.setAmount(remain);
            return rest;
        }

        if (neko.item1.isSimilar(picked)) {
            int space = neko.item1.getMaxStackSize() - neko.item1.getAmount();
            if (space > 0) {
                int add = Math.min(space, picked.getAmount());
                neko.item1.setAmount(neko.item1.getAmount() + add);
                picked.setAmount(picked.getAmount() - add);
                if (picked.getAmount() <= 0) return null;
            }
        }
        return picked;
    }
    /** item2：结构与 item1 相同 */
    private ItemStack storeIntoSlot2(ItemStack picked) {
        if (picked == null || picked.getAmount() <= 0) return null;

        if (neko.item2 == null) {
            int put = Math.min(picked.getAmount(), picked.getMaxStackSize());
            ItemStack toPut = picked.clone();
            toPut.setAmount(put);
            neko.item2 = toPut;

            int remain = picked.getAmount() - put;
            if (remain <= 0) return null;
            ItemStack rest = picked.clone();
            rest.setAmount(remain);
            return rest;
        }

        if (neko.item2.isSimilar(picked)) {
            int space = neko.item2.getMaxStackSize() - neko.item2.getAmount();
            if (space > 0) {
                int add = Math.min(space, picked.getAmount());
                neko.item2.setAmount(neko.item2.getAmount() + add);
                picked.setAmount(picked.getAmount() - add);
                if (picked.getAmount() <= 0) return null;
            }
        }
        return picked;
    }
    /** 嘴巴 item0：上限 1，且必须空槽才能放；返回剩余 */
    private ItemStack storeIntoMouth(ItemStack picked) {
        if (picked == null || picked.getAmount() <= 0) return null;

        if (neko.item0 == null) {
            ItemStack toPut = picked.clone();
            toPut.setAmount(1);
            neko.item0 = toPut;
            neko.updateMouthItem();

            int remain = picked.getAmount() - 1;
            if (remain <= 0) return null;
            ItemStack rest = picked.clone();
            rest.setAmount(remain);
            return rest;
        }

        // 嘴巴已有物品：不堆叠（上限 1），原样返回剩余
        return picked;
    }

    private void finishPickup(ItemStack picked, String ownerName) {
        if (ownerName != null) {
            Player owner = Bukkit.getPlayer(ownerName);
            if (owner != null && owner.isOnline()) {
                owner.sendMessage(Component.text(LangManager.get("pickup", "neko", neko.name, "item", picked.getType().name())));
                Memory.add(ownerName, LangManager.get("mem_pickup_throw", "player", ownerName), LangManager.get("mem_pickup_item", "player", ownerName, "item", picked.getType().name()), 0);
            }
        }

        Main.getInstance().getLogger().info(LangManager.get("mem_pickup_log", "neko", neko.name, "item", picked.getType().name(), "owner", ownerName != null ? ownerName : LangManager.get("mem_unknown_owner")));

        saveNeko();
    }

    @EventHandler
    public void onNekoDeath(EntityDeathEvent event) {
        if (neko == null || neko.entity == null) return;
        if (!event.getEntity().equals(neko.entity)) return;

        neko.removeMouthDisplay();
    }
}