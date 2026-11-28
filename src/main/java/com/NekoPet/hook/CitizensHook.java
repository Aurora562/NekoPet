package com.NekoPet.hook;

import com.NekoPet.LangManager;
import com.NekoPet.Main;
import com.destroystokyo.paper.profile.PlayerProfile;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.api.npc.NPCRegistry;
import net.citizensnpcs.trait.SkinTrait;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 隔离 Citizens 的 API 调用。
 * 没装 Citizens 时，这个类不会被加载（Main 里用反射/条件判断）。
 */
public class CitizensHook {

    /** Citizens 侧 marker，标识"这只 NPC 是 NekoPet 的"。固定值，不依赖可变 name。 */
    public static final String NEKO_MARKER_KEY = "neko_entity";
    public static final String NEKO_MARKER_VAL = "neko";

    private static boolean available = false;

    public static void init() {
        org.bukkit.plugin.Plugin citizens = Bukkit.getPluginManager().getPlugin("Citizens");
        available = citizens != null;
        Main.getInstance().getLogger().info("[CitizensHook] plugin present: " + available);
    }

    /** 插件是否装了（init 时确定，不动态探测）。用于"是否回退配置"判断。 */
    public static boolean isPluginPresent() {
        return available;
    }

    /** 动态：registry 当前是否可用（Citizens 可能还没 enable 完 / 已 disable）。用于"现在能不能调 Citizens API"判断。 */
    public static boolean isAvailable() {
        if (!available) return false;
        try {
            CitizensAPI.getNPCRegistry();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ===================== 生成 =====================

    /**
     * 人形态：生成一个 Citizens NPC 并立即 spawn，返回 NPC 对象（或 null）。
     * 同步设置皮肤名（Citizens 内部异步拉取纹理）。
     * 如需等皮肤加载完再做后续操作，用 createNpcWithSkinPreload + waitForSkinReady。
     */
    public static NPC spawnHumanNpc(Location location, String name, String skin) {
        if (!available) return null;
        try {
            NPCRegistry registry = CitizensAPI.getNPCRegistry();
            NPC npc = registry.createNPC(EntityType.PLAYER, name);
            if (npc == null) return null;

            npc.data().setPersistent(NEKO_MARKER_KEY, NEKO_MARKER_VAL);

            SkinTrait skinTrait = npc.getOrAddTrait(SkinTrait.class);
            String s = (skin == null || skin.isBlank()) ? "Herobrine" : skin;
            try {
                skinTrait.setSkinName(s);
            } catch (Throwable t) {
                Main.getInstance().getLogger().warning(LangManager.get("citizens_skin_set_fail", "error", t.getMessage()));
                try {
                    skinTrait.setSkinName("Herobrine");
                } catch (Throwable ignored) {}
            }

            npc.spawn(location);
            return npc;
        } catch (Throwable t) {
            Main.getInstance().getLogger().warning(LangManager.get("citizens_create_fail", "error", t.getMessage()));
            return null;
        }
    }

    /**
     * 预创建 NPC（不 spawn），触发 Citizens 后台拉皮肤。
     * 调用方延迟 spawn，然后可选 waitForSkinReady 等皮肤就绪。
     */
    public static NPC createNpcWithSkinPreload(String name, String skin) {
        if (!available) return null;
        try {
            NPCRegistry registry = CitizensAPI.getNPCRegistry();
            NPC npc = registry.createNPC(EntityType.PLAYER, name);
            if (npc == null) return null;

            npc.data().setPersistent(NEKO_MARKER_KEY, NEKO_MARKER_VAL);

            SkinTrait skinTrait = npc.getOrAddTrait(SkinTrait.class);
            String s = (skin == null || skin.isBlank()) ? "Herobrine" : skin;
            try {
                skinTrait.setSkinName(s);
            } catch (Throwable t) {
                Main.getInstance().getLogger().warning(LangManager.get("citizens_set_skin_name_fail", "error", t.getMessage()));
                try {
                    skinTrait.setSkinName("Herobrine");
                } catch (Throwable ignored) {}
            }

            return npc;
        } catch (Throwable t) {
            Main.getInstance().getLogger().warning(LangManager.get("citizens_precreate_fail", "error", t.getMessage()));
            return null;
        }
    }

    // ===================== 查询 =====================

    public static Entity getNpcEntity(NPC npc) {
        if (!available || npc == null) return null;
        try {
            if (!npc.isSpawned()) return null;
            return npc.getEntity();
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 由 Bukkit Entity 反查 Citizens NPC（夺舍用）。
     * 找不到返回 null。
     */
    public static NPC getNpcByEntity(Entity entity) {
        if (!available || entity == null) return null;
        try {
            return CitizensAPI.getNPCRegistry().getNPC(entity);
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean isNekoNpc(NPC npc) {
        if (npc == null) return false;
        try {
            return NEKO_MARKER_VAL.equals(npc.data().get(NEKO_MARKER_KEY));
        } catch (Throwable t) {
            return false;
        }
    }

    // ===================== 清理 =====================

    public static void removeNpc(NPC npc) {
        if (!available || npc == null) return;
        try {
            if (npc.isSpawned()) npc.despawn();
        } catch (Throwable ignored) {}
        try {
            npc.destroy();
        } catch (Throwable ignored) {}
        try {
            CitizensAPI.getNPCRegistry().deregister(npc);
        } catch (Throwable ignored) {}
    }

    /**
     * 按 marker 清理所有属于 NekoPet 的 Citizens NPC。
     * 不依赖 name —— 改名/崩溃残留都能清。
     * Citizens 未就绪时返回 0（不抛异常）。
     */
    public static int removeNekoNpcs() {
        if (!available) return 0;

        NPCRegistry registry;
        try {
            registry = CitizensAPI.getNPCRegistry();
        } catch (Throwable t) {
            Main.getInstance().getLogger().info(LangManager.get("citizens_registry_unavailable", "error", t.getMessage()));
            return 0;
        }

        int count = 0;
        List<NPC> snapshot = new ArrayList<>();
        try {
            for (NPC npc : registry) snapshot.add(npc);
        } catch (Throwable t) {
            return 0;
        }

        for (NPC npc : snapshot) {
            if (!isNekoNpc(npc)) continue;
            removeNpc(npc);
            count++;
        }
        return count;
    }

    // ===================== 皮肤就绪检测 =====================

    /**
     * 判断皮肤是否已就绪（NPC 必须已 spawn）。
     * 优先看 SkinTrait.getTexture()（纹理已拉到），PlayerProfile.hasTextures() 兜底。
     */
    public static boolean isSkinReady(NPC npc) {
        if (!available || npc == null) return false;
        try {
            // 1) SkinTrait 层：纹理已拉到
            SkinTrait skinTrait = npc.getOrAddTrait(SkinTrait.class);
            String texture = skinTrait.getTexture();
            if (texture != null && !texture.isBlank()) return true;

            // 2) Profile 层兜底
            Entity e = npc.getEntity();
            if (e instanceof Player p) {
                PlayerProfile profile = p.getPlayerProfile();
                return profile != null && profile.hasTextures();
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 轮询等皮肤就绪（NPC 必须已 spawn）。
     * 不阻塞主线程：每 5 tick 查一次，就绪或超时后 cancel。
     *
     * @param npc      NPC
     * @param maxTicks 最多等多少 tick（5 tick 轮询一次，100 tick = 5 秒）
     * @param onReady  ready=true 皮肤就绪；ready=false 超时或 NPC 失效（保证只调一次）
     */
    public static void waitForSkinReady(NPC npc, int maxTicks, Consumer<Boolean> onReady) {
        if (!available || npc == null) {
            safeAccept(onReady, false);
            return;
        }

        final int interval = 5;
        final int[] elapsed = {0};
        final boolean[] done = {false};
        final BukkitTask[] holder = new BukkitTask[1];

        holder[0] = Bukkit.getScheduler().runTaskTimer(Main.getInstance(), () -> {
            if (done[0]) return;
            elapsed[0] += interval;

            // NPC 失效 → 取消
            Entity e;
            try {
                e = npc.getEntity();
            } catch (Throwable t) {
                e = null;
            }
            if (e == null || !e.isValid()) {
                done[0] = true;
                holder[0].cancel();
                safeAccept(onReady, false);
                return;
            }

            if (isSkinReady(npc)) {
                done[0] = true;
                holder[0].cancel();
                safeAccept(onReady, true);
                return;
            }

            if (elapsed[0] >= maxTicks) {
                done[0] = true;
                holder[0].cancel();
                Main.getInstance().getLogger().warning(
                        LangManager.get("citizens_skin_wait_timeout", "ticks", String.valueOf(maxTicks)));
                safeAccept(onReady, false);
            }
        }, interval, interval);
    }

    private static void safeAccept(Consumer<Boolean> callback, boolean value) {
        if (callback == null) return;
        try {
            callback.accept(value);
        } catch (Throwable t) {
            Main.getInstance().getLogger().warning(LangManager.get("citizens_skin_callback_error", "error", t.getMessage()));
            t.printStackTrace();
        }
    }
}