package com.NekoPet;

import com.NekoPet.Memory.Memory;
import com.NekoPet.hook.CitizensHook;
import com.destroystokyo.paper.entity.ai.VanillaGoal;
import net.citizensnpcs.api.npc.NPC;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Locale;
import java.util.Map;
import java.util.Random;

import static com.NekoPet.hook.CitizensHook.removeNpc;


public class Neko {
    private final JavaPlugin plugin;

    public String name, color, info;
    public Map<String, Integer> AffinityMAP;
    public ItemStack item0, item1, item2;
    public Location location;
    public boolean form;
    public String skin;

    public Entity entity; // 当前绑定的实体
    private final NamespacedKey pdcKey;

    public NPC citizensNpc;
    private ItemDisplay mouthDisplay;
    private BukkitTask mouthFollowTask;
    private BukkitTask followStopTask;
    private BukkitTask catFollowLoopTask;
    private BukkitTask humanWanderTask;

    /** PDC 固定值，不依赖 name。改名不影响 find/kill/check。 */
    private static final String PDC_VALUE = "neko";

    public Neko(JavaPlugin plugin, String name, String color, String info, boolean form, String skin,
                Map<String, Integer> affinityMAP, Location location,
                ItemStack item0, ItemStack item1, ItemStack item2) {
        this.plugin = plugin;
        this.name = name;
        this.color = color;
        this.info = info;
        this.form = form;
        this.skin = skin;
        this.AffinityMAP = affinityMAP;
        this.location = location;
        this.item0 = item0;
        this.item1 = item1;
        this.item2 = item2;
        this.pdcKey = new NamespacedKey(plugin, "neko_entity");
    }

    public void saveMemory() {
        if (!Memory.isRemote()) {
            Memory.saveToFile();
        }
    }

    // ===================== 实体标识 / 查找 / 清理 =====================

    public void killAllNekoEntities() {
        int count = 0;
        for (World world : Bukkit.getWorlds()) {
            for (Entity e : world.getEntities()) {
                if (e.getPersistentDataContainer().has(pdcKey, PersistentDataType.STRING)) {
                    e.remove();
                    count++;
                }
            }
        }
        if (count > 0) {
            plugin.getLogger().info(LangManager.get("neko_cleaned_entities", "count", String.valueOf(count)));
        }
        this.entity = null;
    }

    public Entity findEntity() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity e : world.getEntities()) {
                if (e.getPersistentDataContainer().has(pdcKey, PersistentDataType.STRING)) {
                    return e;
                }
            }
        }
        return null;
    }

    @Deprecated
    public void checkResidue() {
        Entity keepPdc = null;
        int removedPdc = 0;
        for (World world : Bukkit.getWorlds()) {
            for (Entity e : world.getEntities()) {
                if (!e.getPersistentDataContainer().has(pdcKey, PersistentDataType.STRING)) continue;
                if (keepPdc == null) {
                    keepPdc = e;
                } else {
                    e.remove();
                    removedPdc++;
                }
            }
        }
        if (removedPdc > 0) {
            plugin.getLogger().warning(LangManager.get("neko_residue_pdc", "count", String.valueOf(removedPdc)));
        }

        if (CitizensHook.isAvailable()) {
            NPC keepNpc = null;
            int removedNpc = 0;
            for (NPC npc : net.citizensnpcs.api.CitizensAPI.getNPCRegistry()) {
                if (!CitizensHook.isNekoNpc(npc)) continue;
                if (keepNpc == null) {
                    keepNpc = npc;
                } else {
                    removeNpc(npc);
                    removedNpc++;
                }
            }
            if (removedNpc > 0) {
                plugin.getLogger().warning(LangManager.get("neko_residue_npc", "count", String.valueOf(removedNpc)));
            }
        }
    }

    private void applyCommonEntitySettings(Entity e) {
        e.customName(Component.text(name));
        e.setCustomNameVisible(true);
        e.setPersistent(true);
        e.setInvulnerable(true);
        e.getPersistentDataContainer().set(pdcKey, PersistentDataType.STRING, PDC_VALUE);
    }

    // ===================== 生成 / 刷新 / 删除 =====================

    public void spawnEntity() {
        stopHumanWander();
        if (location == null || location.getWorld() == null) {
            plugin.getLogger().warning(LangManager.get("neko_spawn_no_location"));
            return;
        }

        // ===== 1) 找旧实体并校验形态 =====
        Entity old = findEntity();
        if (old != null) {
            boolean oldIsHuman = CitizensHook.isAvailable() && CitizensHook.getNpcByEntity(old) != null;
            if (oldIsHuman != form) {
                plugin.getLogger().warning(LangManager.get("neko_form_mismatch",
                        "old", oldIsHuman ? LangManager.get("neko_form_human") : LangManager.get("neko_form_cat"),
                        "now", form ? LangManager.get("neko_form_human") : LangManager.get("neko_form_cat")));
                if (oldIsHuman) {
                    NPC oldNpc = CitizensHook.getNpcByEntity(old);
                    if (oldNpc != null) CitizensHook.removeNpc(oldNpc);
                }
                old.remove();
                old = null;
            }
        }

        if (old != null && old.isValid()) {
            this.entity = old;
            if (form) {
                NPC npc = CitizensHook.getNpcByEntity(old);
                if (npc != null) {
                    this.citizensNpc = npc;
                    plugin.getLogger().info(LangManager.get("neko_npc_bound", "uuid", String.valueOf(old.getUniqueId())));
                } else {
                    plugin.getLogger().warning(LangManager.get("neko_old_not_npc"));
                    old.remove();
                    this.entity = null;
                }
            } else {
                plugin.getLogger().info(LangManager.get("neko_old_bound", "uuid", String.valueOf(old.getUniqueId())));
            }
            if (this.entity != null) {
                applyCommonEntitySettings(this.entity);
                updateMouthItem();
                startHumanWander();
                return;
            }
        }

        // ===== 2) 清残留后新建 =====
        killAllNekoEntities();

        // ===== 人形态分支 =====
        if (form) {
            if (!CitizensHook.isPluginPresent()) {
                plugin.getLogger().warning(LangManager.get("neko_citizens_missing"));
                form = false;

                // 落到猫形态分支
            } else if (!CitizensHook.isAvailable()) {
                plugin.getLogger().warning(LangManager.get("neko_citizens_not_ready"));
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (form && entity == null) spawnEntity();
                }, 20L);
                return;
            } else {
                // ===== 1) 预创建（不 spawn），触发皮肤拉取 =====
                NPC npc = CitizensHook.createNpcWithSkinPreload(name, skin);
                if (npc == null) {
                    plugin.getLogger().warning(LangManager.get("neko_npc_precreate_fail"));
                    return;
                }

                final NPC finalNpc = npc;
                final Location finalLoc = location.clone();

                // ===== 2) 延迟 20 tick spawn，给皮肤拉取留时间 =====
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!CitizensHook.isAvailable()) {
                        CitizensHook.removeNpc(finalNpc);
                        return;
                    }
                    try {
                        finalNpc.spawn(finalLoc);
                    } catch (Throwable t) {
                        plugin.getLogger().warning(LangManager.get("neko_npc_spawn_fail", "error", t.getMessage()));
                        CitizensHook.removeNpc(finalNpc);
                        return;
                    }

                    // ===== 3) 轮询等皮肤就绪，最多 100 tick（5 秒）=====
                    CitizensHook.waitForSkinReady(finalNpc, 100, ready -> {
                        // 期间可能被 /neko load 或 refresh 替换，校验实例
                        if (Main.neko != this) return;
                        // 期间可能被 removeEntity 了
                        if (this.citizensNpc != null && this.citizensNpc != finalNpc) return;

                        Entity e = CitizensHook.getNpcEntity(finalNpc);
                        if (e == null) return;

                        this.entity = e;
                        this.citizensNpc = finalNpc;
                        applyCommonEntitySettings(e);

                        // 皮肤就绪后再同步位置，避免皮肤刷新导致坐标乱跳
                        try {
                            finalNpc.teleport(finalLoc,
                                    org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
                        } catch (Throwable t) {
                            plugin.getLogger().warning(LangManager.get("neko_sync_pos_fail", "error", t.getMessage()));
                        }

                        updateMouthItem();
                        startHumanWander();

                        plugin.getLogger().info(LangManager.get("neko_npc_ready",
                                "state", ready ? LangManager.get("neko_skin_loaded") : LangManager.get("neko_skin_timeout"),
                                "uuid", String.valueOf(e.getUniqueId())));
                    });
                }, 20L);
                return;
            }
        }

        // ===== 猫形态分支 =====
        LivingEntity spawned;
        try {
            spawned = (LivingEntity) location.getWorld().spawnEntity(location, EntityType.CAT);
        } catch (Exception e) {
            plugin.getLogger().warning(LangManager.get("neko_spawn_cat_fail", "error", e.getMessage()));
            return;
        }
        applyCommonEntitySettings(spawned);
        spawned.setRemoveWhenFarAway(false);
        spawned.setAI(true);

        if (spawned instanceof Cat cat) {
            Cat.Type type = Cat.Type.BLACK;
            if (color != null) {
                String key = color.trim().toLowerCase(Locale.ROOT);
                if (key.matches("[a-z0-9_.\\-]+")) {
                    try {
                        Cat.Type found = io.papermc.paper.registry.RegistryAccess.registryAccess()
                                .getRegistry(io.papermc.paper.registry.RegistryKey.CAT_VARIANT)
                                .get(NamespacedKey.minecraft(key));
                        if (found != null) type = found;
                    } catch (IllegalArgumentException ignored) {
                        plugin.getLogger().warning(LangManager.get("neko_invalid_color", "color", color));
                    }
                } else {
                    plugin.getLogger().warning(LangManager.get("neko_invalid_color", "color", color));
                }
            }
            cat.setCatType(type);
            cat.setCollarColor(DyeColor.PINK);
            cat.setTamed(true);
            cat.setOwner(null);
            cat.setSitting(false);
            cat.setLyingDown(false);
            cat.setCanPickupItems(true);
            Bukkit.getMobGoals().removeGoal(cat, VanillaGoal.CAT_AVOID_ENTITY);
        }

        AttributeInstance speedAttr = spawned.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED);
        if (speedAttr != null) {
            speedAttr.setBaseValue(0.18);
        }

        this.entity = spawned;
        plugin.getLogger().info(LangManager.get("neko_entity_bound", "uuid", String.valueOf(spawned.getUniqueId())));
        updateMouthItem();
        startHumanWander();
    }

    public void refreshEntity() {
        plugin.getLogger().info(LangManager.get("neko_refresh_start"));
        removeEntity();
        spawnEntity();
        plugin.getLogger().info(LangManager.get("neko_refresh_done",
                "state", entity != null ? LangManager.get("neko_bind_success") : LangManager.get("neko_bind_fail")));
    }

    public Location getRealLocation() {
        if (isEntityUsable()) {
            return entity.getLocation();
        }
        Entity found = findEntity();
        if (found != null && found.isValid()) {
            this.entity = found;
            return found.getLocation();
        }
        plugin.getLogger().warning(LangManager.get("neko_no_entity_saved_loc"));
        return location;
    }

    public void removeEntity() {
        stopHumanWander();
        cancelFollowStopTask();
        stopCatFollowLoop();
        removeMouthDisplay();

        if (citizensNpc != null) {
            try {
                removeNpc(citizensNpc);
            } catch (Exception e) {
                plugin.getLogger().warning(LangManager.get("neko_remove_npc_fail", "error", e.getMessage()));
            }
            citizensNpc = null;
            entity = null;
            return;
        }

        if (entity != null) {
            try {
                entity.remove();
            } catch (Exception ignored) {}
            entity = null;
        }
    }

    public void removeNeko() {
        stopHumanWander();
        cancelFollowStopTask();
        stopCatFollowLoop();
        removeMouthDisplay();

        if (entity != null) {
            try {
                entity.remove();
            } catch (Throwable ignored) {}
            entity = null;
        }

        citizensNpc = null;

        killAllNekoEntities();
    }

    /**
     * 实体是否可用。
     * 人形态用 entity.isValid() 而不是 citizensNpc.isSpawned()
     * —— Citizens spawn 后 1 tick 内 isSpawned() 可能 false，会误挡 updateMouthItem。
     */
    public boolean isEntityUsable() {
        if (entity == null || !entity.isValid()) return false;
        if (form) {
            return citizensNpc != null;
        }
        return !entity.isDead();
    }

    // ===================== 跟随 =====================

    public void followPlayer(Player player, long timeoutMs) {
        if (!isEntityUsable()) return;
        if (player == null || !player.isOnline()) return;
        stopHumanWander();

        double distance = entity.getLocation().distanceSquared(player.getLocation());

        // ---------- Citizens 分支 ----------
        if (form && citizensNpc != null) {
            if (distance >= 200) {
                // 太远：传送贴脸
                entity.teleport(player.getLocation().clone().add(1, 0, 1));
                citizensNpc.getNavigator().cancelNavigation();
            } else if (distance > 25) {
                setCitizensTargetWithRetry(player, 3);
            } else {
                // ≤5 格：只停移动，会话保留
                citizensNpc.getNavigator().cancelNavigation();
            }
            // 无论远近/传送，都建立会话（超时只首次启动，不刷新）
            startCatFollowLoop(player);
            startFollowTimeoutOnce(timeoutMs);
            lookAtPlayer(player);
            return;
        }

        // ---------- Mob 分支 ----------
        if (!(entity instanceof Mob mob)) return;

        if (distance >= 400) {
            // 太远：传送贴脸
            entity.teleport(player.getLocation().clone().add(1, 0, 1));
            mob.getPathfinder().stopPathfinding();
        } else if (distance > 25) {
            mob.getPathfinder().moveTo(player.getLocation(), 1.0D);
        } else {
            // ≤5 格：只停移动，会话保留
            mob.getPathfinder().stopPathfinding();
        }

        // 无论远近/传送，都建立会话（超时只首次启动，不刷新）
        startCatFollowLoop(player);
        startFollowTimeoutOnce(timeoutMs);
        lookAtPlayer(player);
    }

    public void stopFollow() {
        stopCatFollowLoop();
        cancelFollowStopTask();
        if (form && citizensNpc != null) {
            citizensNpc.getNavigator().cancelNavigation();
        } else if (entity instanceof Mob mob) {
            mob.getPathfinder().stopPathfinding();
        }
        startHumanWander();
    }

    private void setCitizensTargetWithRetry(Player player, int retriesLeft) {
        if (!isEntityUsable() || citizensNpc == null) return;
        if (player == null || !player.isOnline()) return;

        try {
            citizensNpc.getNavigator().setTarget(player, false);
        } catch (Exception e) {
            plugin.getLogger().warning(LangManager.get("neko_set_target_fail", "error", e.getMessage()));
        }

        if (retriesLeft > 0) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!isEntityUsable() || citizensNpc == null) return;
                if (player == null || !player.isOnline()) return;
                if (citizensNpc.getNavigator().isNavigating()) return;
                double d = entity.getLocation().distanceSquared(player.getLocation());
                if (d <= 25) return;
                setCitizensTargetWithRetry(player, retriesLeft - 1);
            }, 2L);
        }
    }

    private void startCatFollowLoop(Player player) {
        if (catFollowLoopTask != null) return;
        catFollowLoopTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            // 会话有效性检查：失效 / 下线 → 结束会话
            if (!isEntityUsable()) {
                stopFollow();
                return;
            }
            if (player == null || !player.isOnline()) {
                stopFollow();
                return;
            }

            double d = entity.getLocation().distanceSquared(player.getLocation());

            // ---------- Citizens 分支 ----------
            if (form && citizensNpc != null) {
                if (d >= 200) {
                    entity.teleport(player.getLocation().clone().add(1, 0, 1));
                    citizensNpc.getNavigator().cancelNavigation();
                } else if (d > 25) {
                    setCitizensTargetWithRetry(player, 3);
                } else {
                    // ≤5 格：只停移动，循环继续活着，走远自动追
                    citizensNpc.getNavigator().cancelNavigation();
                }
                return;
            }

            // ---------- Mob 分支 ----------
            if (!(entity instanceof Mob m)) {
                stopFollow();
                return;
            }

            if (d >= 400) {
                entity.teleport(player.getLocation().clone().add(1, 0, 1));
                m.getPathfinder().stopPathfinding();
            } else if (d > 25) {
                m.getPathfinder().moveTo(player.getLocation(), 1.0D);
            } else {
                // ≤5 格：只停移动，循环继续活着，走远自动追
                m.getPathfinder().stopPathfinding();
            }
        }, 10L, 10L);
    }

    private void stopCatFollowLoop() {
        if (catFollowLoopTask != null) {
            catFollowLoopTask.cancel();
            catFollowLoopTask = null;
        }
    }

    private void startFollowTimeoutOnce(long timeoutMs) {
        if (followStopTask != null) return;   // 已有计时，不刷新
        long ticks = timeoutMs <= 0 ? 1L : Math.max(1L, timeoutMs / 50L);
        followStopTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            followStopTask = null;
            stopFollow();
        }, ticks);
    }

    private void cancelFollowStopTask() {
        if (followStopTask != null) {
            followStopTask.cancel();
            followStopTask = null;
        }
    }

    // ===================== 视线 =====================

    public void lookAtPlayer(Player player) {
        if (entity == null || player == null) return;
        if(!player.isOnline()) return;
        Location entityLoc = entity.getLocation();
        Location playerLoc = player.getLocation();
        double dx = playerLoc.getX() - entityLoc.getX();
        double dy = playerLoc.getY() - entityLoc.getY();
        double dz = playerLoc.getZ() - entityLoc.getZ();
        double distanceXZ = Math.sqrt(dx * dx + dz * dz);

        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(-dy, distanceXZ));

        entityLoc.setYaw(yaw);
        entityLoc.setPitch(pitch);
        try {
            entity.teleport(entityLoc);
        } catch (Exception ignored) {}
    }

    // ===================== 嘴部展示物 =====================

    public void updateMouthItem() {
        removeMouthDisplay();
        if (this.item0 == null) return;
        if (entity == null || !entity.isValid()) return;

        if (entity instanceof Cat cat) {
            mouthDisplay = cat.getWorld().spawn(cat.getLocation(), ItemDisplay.class, display -> {
                display.setItemStack(this.item0);
                display.setTransformation(mouthTransform(0, 0.25f, 0));
                display.setBillboard(Display.Billboard.FIXED);
                display.setInvulnerable(true);
                display.setPersistent(false);
            });
            cat.addPassenger(mouthDisplay);
            return;
        }

        if (form && citizensNpc != null) {
            mouthDisplay = entity.getWorld().spawn(entity.getLocation(), ItemDisplay.class, display -> {
                display.setItemStack(this.item0);
                display.setTransformation(mouthTransform(0, 0.3f, 0.12f));
                display.setBillboard(Display.Billboard.FIXED);
                display.setInvulnerable(true);
                display.setPersistent(false);
            });
            try {
                entity.addPassenger(mouthDisplay);
            } catch (Exception e) {
                plugin.getLogger().warning(LangManager.get("neko_mouth_passenger_fail", "error", e.getMessage()));
                if (mouthDisplay != null && mouthDisplay.isValid()) mouthDisplay.remove();
                mouthDisplay = null;
                fallbackHumanMouthFollow();
            }
        }
    }

    private Transformation mouthTransform(float x, float y, float z) {
        return new Transformation(new Vector3f(x, y, z), new Quaternionf(),
                new Vector3f(0.5f, 0.5f, 0.5f), new Quaternionf());
    }

    private void fallbackHumanMouthFollow() {
        if (entity == null || !entity.isValid() || !form) return;
        Location headLoc = calcHumanMouthLocation();
        if (headLoc == null || headLoc.getWorld() == null) return;

        mouthDisplay = headLoc.getWorld().spawn(headLoc, ItemDisplay.class, display -> {
            display.setItemStack(this.item0);
            display.setTransformation(mouthTransform(0, 0, 0));
            display.setBillboard(Display.Billboard.FIXED);
            display.setInvulnerable(true);
            display.setPersistent(false);
        });
        try {
            mouthDisplay.setTeleportDuration(1);
        } catch (Throwable ignored) {}

        mouthFollowTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (mouthDisplay == null || !mouthDisplay.isValid()) return;
            if (entity == null || !entity.isValid()) {
                removeMouthDisplay();
                return;
            }
            Location loc = calcHumanMouthLocation();
            if (loc != null && loc.getWorld() != null) mouthDisplay.teleport(loc);
        }, 1L, 1L);
    }

    private Location calcHumanMouthLocation() {
        if (entity == null) return null;
        Location loc = entity.getLocation();
        double yawRad = Math.toRadians(loc.getYaw());
        double dx = -Math.sin(yawRad) * 0.21;
        double dz = Math.cos(yawRad) * 0.21;
        return loc.clone().add(dx, 1.47, dz);
    }

    public void removeMouthDisplay() {
        if (mouthDisplay != null && mouthDisplay.isValid()) mouthDisplay.remove();
        mouthDisplay = null;
        if (mouthFollowTask != null) {
            mouthFollowTask.cancel();
            mouthFollowTask = null;
        }
    }

    // ===================== 区块票据 =====================

    private Chunk ticketChunk;

    public void updateChunkTicket(JavaPlugin plugin) {
        Location loc = getRealLocation();
        if (loc == null || loc.getWorld() == null) return;
        Chunk newChunk = loc.getChunk();
        if (ticketChunk != null && !ticketChunk.equals(newChunk)) {
            ticketChunk.removePluginChunkTicket(plugin);
            ticketChunk = null;
        }
        if (ticketChunk == null) {
            newChunk.addPluginChunkTicket(plugin);
            ticketChunk = newChunk;
        }
    }

    public void releaseChunkTicket(JavaPlugin plugin) {
        if (ticketChunk != null) {
            ticketChunk.removePluginChunkTicket(plugin);
            ticketChunk = null;
        }
    }

    @Deprecated
    public void teleportTo(Location target) {
        stopHumanWander();
        if (target == null || target.getWorld() == null) return;
        if (form && citizensNpc != null) {
            try {
                citizensNpc.teleport(target,
                        org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
            } catch (Exception e) {
                plugin.getLogger().warning(LangManager.get("neko_teleport_fail", "error", e.getMessage()));
                if (entity != null) entity.teleport(target);
            }
        } else {
            if (entity != null) entity.teleport(target);
        }
        this.location = target;
    }

    private final Random wanderRnd = new Random();
    /**
     * 人形态游走。非人形态 / 未就绪直接 return，不再依赖外部 IfNeeded 判断。
     */
    public void startHumanWander() {
        if (!form || citizensNpc == null) return;
        if (humanWanderTask != null) return;
        if (!isEntityUsable()) return;

        scheduleNextWander();
    }

    private void scheduleNextWander() {
        // 2~8 秒随机停留：2*20 ~ 8*20 tick
        long delay = (2 + wanderRnd.nextInt(7)) * 20L;   // 2..8 秒
        humanWanderTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            humanWanderTask = null;

            // 条件不满足就停
            if (!form || citizensNpc == null || !isEntityUsable()) {
                return;
            }

            Location base = getRealLocation();
            if (base == null) {
                scheduleNextWander();
                return;
            }

            // 5~8 格随机距离
            double angle = wanderRnd.nextDouble() * Math.PI * 2;
            double dist = 5 + wanderRnd.nextDouble() * 3;   // 5..8
            Location target = base.clone().add(Math.cos(angle) * dist, 0, Math.sin(angle) * dist);

            try {
                citizensNpc.getNavigator().setTarget(target);
            } catch (Exception e) {
                plugin.getLogger().warning(LangManager.get("neko_wander_fail", "error", e.getMessage()));
            }

            // 排下一次
            scheduleNextWander();
        }, delay);
    }

    public void stopHumanWander() {
        if (humanWanderTask != null) {
            humanWanderTask.cancel();
            humanWanderTask = null;
        }
    }

    public void turnNeko(boolean f) {
        stopHumanWander();
        if (f && !CitizensHook.isAvailable()) {
            plugin.getLogger().warning(LangManager.get("neko_turn_fail"));
            form = false;
            Main.saveNeko();
            return;
        }
        form = f;
        Main.saveNeko();
        Main.loadNeko();
    }
}