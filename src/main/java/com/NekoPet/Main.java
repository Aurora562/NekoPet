package com.NekoPet;

import com.NekoPet.Memory.Memory;
import com.NekoPet.Memory.SaveItem;
import com.NekoPet.hook.CitizensHook;
import com.NekoPet.module.*;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import static com.NekoPet.NekoUtil.*;

public class Main extends JavaPlugin {
    private static Main instance;
    private final List<NekoModule> modules = new ArrayList<>();

    public static AI ai ;
    public static Neko neko;
    public static String API_,URL_, MODEL_;
    public static boolean pack=false,welcome=false;
    public static String memory="";
    public static boolean thinking=false;


    @Override
    public void onEnable() {
        instance = this;

        saveDefaultConfig();

        String[] art = {
                "     _---_           _---_",
                "    /     \\         /     \\",
                "   /       \\_______/       \\",
                "  |                         |",
                "  |             |           |",
                "  |          ---|---        |",
                "  |             |           |",
                "  |                         |",
                "   -_______________________-",
                "            N E K O"
        };
        loadNeko();
        CitizensHook.init();

        if (CitizensHook.isAvailable()) {
            Bukkit.getScheduler().runTaskLater(this, () -> {
                try {
                    int n = CitizensHook.removeNekoNpcs();
                    if (n > 0) getLogger().info(LangManager.get("log_citizens_removed_on_start", "count", String.valueOf(n)));
                } catch (Throwable t) {
                    getLogger().warning(LangManager.get("log_citizens_clean_fail", "error", t.getMessage()));
                }
            }, 20L);
        }

        // ===== 加载 Neko（只读配置 + 刷实体，不碰 Citizens 清理）=====
        loadNeko();

        if (!CitizensHook.isAvailable() && neko != null && neko.form) {
            neko.form = false;
            getLogger().warning(LangManager.get("log_citizens_not_installed"));
        }

        // ===== AI 配置校验 =====
        if (API_ == null || API_.isBlank()
                || URL_ == null || URL_.isBlank()
                || MODEL_ == null || MODEL_.isBlank()
                || API_.length() < 4) {
            getLogger().warning(LangManager.get("log_ai_not_configured"));
            ai = null;
        } else {
            ai = new AI(API_, URL_, MODEL_);
            getLogger().info(LangManager.get("log_ai_loaded"));
        }

        registerCommandSafely("neko");

        getLogger().info(LangManager.get("log_memory_loading", "name", neko.name));
        Memory.init(this, neko.name, memory);

        getLogger().info(LangManager.get("log_modules_loading", "name", neko.name));

        modules.add(new WelcomeModule());
        modules.add(new ChatModule());
        modules.add(new FeedModule());
        modules.add(new PickupModule());
        modules.add(new MoveModule());

        for (NekoModule module : modules) {
            module.onEnable(this);
        }

        getLogger().info(LangManager.get("log_plugin_enabled"));

        Bukkit.getConsoleSender().sendMessage("§b");
        for (String line : art) {
            Bukkit.getConsoleSender().sendMessage("§b" + line);
        }

        Memory.cleanup();

        getServer().getScheduler().runTaskTimerAsynchronously(this, () -> {
            try {
                saveNeko();
                Memory.cleanup();
            } catch (Exception e) {
                getLogger().warning(LangManager.get("log_memory_clean_error", "error", e.getMessage()));
                e.printStackTrace();
            }
        }, 20 * 60 * 60, 20 * 60 * 60);
    }
    @Override
    public void onDisable() {
        // 先存盘：getRealLocation() 此时还能拿到实体实时坐标
        saveNeko();
        Memory.saveToFile();   // 联网模式下什么都不做

        if (neko != null) {
            neko.releaseChunkTicket(this);
            neko.removeNeko();   // removeEntity + Citizens marker 清 + PDC 全清（含孤儿）
        }

        for (NekoModule module : modules) {
            module.onDisable(this);
        }

        getLogger().info(LangManager.get("log_plugin_disabled"));
    }

    public static Main getInstance() {
        return instance;
    }
    private void registerCommandSafely(String commandName) {
        PluginCommand command = getCommand(commandName);
        //
        getLogger().info(LangManager.get("log_registering_cmd", "cmd", commandName));
        getLogger().info(LangManager.get("log_register_get_command", "cmd", String.valueOf(command)));

        if (command != null) {
            command.setExecutor(this);
            getLogger().info(LangManager.get("log_register_ok", "cmd", commandName));
        } else {
            getLogger().warning(LangManager.get("log_register_undefined", "cmd", commandName));
        }
    }


    @Override
    public boolean onCommand(@NotNull CommandSender sender, Command cmd, @NotNull String label, String @NotNull [] args) {
        if (cmd.getName().equalsIgnoreCase("neko")) {

            if (sender.hasPermission("neko.use")) {
                if (args.length >= 1) {
                    switch (args[0]) {
                        case "affinity" -> {
                            if (sender instanceof Player player) {
                                if (neko.AffinityMAP.containsKey(sender.getName())) {
                                    player.sendMessage(Component.text(LangManager.get("affinity_result",
                                            "player", player.getName(),
                                            "value", String.valueOf(neko.AffinityMAP.get(player.getName())))));
                                } else {
                                    player.sendMessage(Component.text(LangManager.get("affinity_no_data")));
                                    player.sendMessage(Component.text(LangManager.get("affinity_creating")));
                                    neko.AffinityMAP.put(sender.getName(),0);
                                }
                            }else{
                                sender.sendMessage(Component.text(LangManager.get("only_player")));
                            }

                        }
                        case "show" -> {
                            sender.sendMessage(Component.text(LangManager.get("show_name", "value", String.valueOf(neko.name))));
                            sender.sendMessage(Component.text(LangManager.get("show_color", "value", String.valueOf(neko.color))));
                            sender.sendMessage(Component.text(LangManager.get("show_form", "value", String.valueOf(neko.form))));
                            sender.sendMessage(Component.text(LangManager.get("show_skin", "value", String.valueOf(neko.skin))));
                            sender.sendMessage(Component.text(LangManager.get("show_welcome", "value", String.valueOf(welcome))));
                            sender.sendMessage(Component.text(LangManager.get("show_thinking", "value", String.valueOf(thinking))));
                            sender.sendMessage(Component.text(LangManager.get("show_pack", "value", String.valueOf(pack))));
                            sender.sendMessage(Component.text(LangManager.get("show_memory", "value", String.valueOf(memory))));

                            sender.sendMessage(Component.text(LangManager.get("show_memory_save", "value", String.valueOf(Memory.memory_save))));
                            sender.sendMessage(Component.text(LangManager.get("show_memory_vague", "value", String.valueOf(Memory.memory_vague))));
                            sender.sendMessage(Component.text(LangManager.get("show_item", "value", getItemList())));
                            sender.sendMessage(Component.text(LangManager.get("show_ticket", "value", String.valueOf(getPluginChunkTicketCount(this)))));

                            String keyPreview = (API_ == null || API_.isBlank())
                                    ? LangManager.get("not_configured")
                                    : API_.substring(0, Math.min(7, API_.length())) + "......";
                            sender.sendMessage(Component.text(LangManager.get("show_ai_api", "value", keyPreview)));
                            sender.sendMessage(Component.text(LangManager.get("show_ai_url", "value",
                                    URL_ == null || URL_.isBlank() ? LangManager.get("not_configured") : URL_)));
                            sender.sendMessage(Component.text(LangManager.get("show_ai_model", "value",
                                    MODEL_ == null || MODEL_.isBlank() ? LangManager.get("not_configured") : MODEL_)));
                        }
                        case "form" -> {
                            if(args.length==2) {
                                final boolean f;
                                if (args[1].equals("true")) {
                                    f = true;
                                } else if (args[1].equals("false")) {
                                    f = false;
                                } else {
                                    sender.sendMessage(Component.text(LangManager.get("input_boolean")));
                                    return true;
                                }

                                if (sender.hasPermission("neko.alter")) {
                                    sender.sendMessage(Component.text(LangManager.get("form_permission_switch")));
                                    neko.turnNeko(f);
                                    sender.sendMessage(Component.text(LangManager.get("form_success")));
                                } else {
                                    sender.sendMessage(Component.text(LangManager.get("form_asking")));

                                    if (sender instanceof Player player) {
                                        NekoChoice(player, LangManager.get("choice_q_form"))
                                                .thenAccept(agree -> {

                                                    Bukkit.getScheduler().runTask(this, () -> {
                                                        if (agree) {
                                                            neko.turnNeko(f);
                                                            player.sendMessage(Component.text(LangManager.get("form_success")));
                                                        } else {
                                                            player.sendMessage(Component.text(LangManager.get("form_refuse", "neko", neko.name)));
                                                        }
                                                    });
                                                });
                                    }
                                }
                            }else{
                                sender.sendMessage(Component.text(LangManager.get("form_usage")));
                            }
                        }
                        case "alter" -> {
                            if (sender.hasPermission("neko.alter")){
                                if(args.length>=3) {
                                    neko.stopHumanWander();
                                    switch (args[1]) {
                                        case "name" -> {
                                            neko.name = args[2];
                                            Memory.updateNekoName(args[2]);
                                            Memory.setMemoryConfig(memory);
                                            neko.refreshEntity();
                                        }
                                        case "color" -> {
                                            neko.color = args[2];
                                            neko.refreshEntity();
                                        }
                                        case "info" -> {
                                            neko.info = args[2];
                                            sender.sendMessage(LangManager.get("alter_success"));
                                        }
                                        case "skin" -> {
                                            neko.skin = args[2];
                                            if (neko.form) {
                                                neko.refreshEntity();
                                            }
                                            sender.sendMessage(Component.text(LangManager.get("alter_skin_set", "skin", args[2])));
                                        }
                                        case "welcome" -> {
                                            if (args[2].equals("true")) {
                                                welcome = true;
                                                sender.sendMessage(LangManager.get("alter_success"));
                                            } else if (args[2].equals("false")) {
                                                welcome = false;
                                                sender.sendMessage(LangManager.get("alter_success"));
                                            } else {
                                                sender.sendMessage(Component.text(LangManager.get("input_boolean")));
                                            }
                                        }
                                        case "thinking" -> {
                                            if (args[2].equals("true")) {
                                                thinking = true;
                                                sender.sendMessage(LangManager.get("alter_success"));
                                            } else if (args[2].equals("false")) {
                                                thinking = false;
                                                sender.sendMessage(LangManager.get("alter_success"));
                                            } else {
                                                sender.sendMessage(Component.text(LangManager.get("input_boolean")));
                                            }
                                        }
                                        case "pack" -> {
                                            if (args[2].equals("true")) {
                                                pack = true;
                                                sender.sendMessage(LangManager.get("alter_success"));
                                            } else if (args[2].equals("false")) {
                                                pack = false;
                                                sender.sendMessage(LangManager.get("alter_success"));
                                            } else {
                                                sender.sendMessage(Component.text(LangManager.get("input_boolean")));
                                            }

                                            return true;
                                        }
                                        case "item" -> {
                                            if (!(sender instanceof Player player)) {
                                                sender.sendMessage(Component.text(LangManager.get("only_player")));
                                                return true;
                                            }

                                            int slot;
                                            try {
                                                slot = Integer.parseInt(args[2]);
                                            } catch (NumberFormatException e) {
                                                sender.sendMessage(Component.text(LangManager.get("slot_invalid")));
                                                return true;
                                            }

                                            if (slot < 0 || slot > 2) {
                                                sender.sendMessage(Component.text(LangManager.get("slot_invalid")));
                                                return true;
                                            }

                                            ItemStack hand = player.getInventory().getItemInMainHand();
                                            ItemStack value = (hand == null || hand.getType() == Material.AIR)
                                                    ? null
                                                    : hand.clone();

                                            // item0 只存 1 个，item1/item2 保留原数量
                                            if (value != null && slot == 0) {
                                                value.setAmount(1);
                                            }

                                            switch (slot) {
                                                case 0 -> neko.item0 = value;
                                                case 1 -> neko.item1 = value;
                                                case 2 -> neko.item2 = value;
                                            }

                                            neko.updateMouthItem();
                                            saveNeko();

                                            if (value == null) {
                                                sender.sendMessage(Component.text(LangManager.get("slot_cleared", "slot", String.valueOf(slot))));
                                            } else {
                                                sender.sendMessage(Component.text(LangManager.get("slot_set",
                                                        "slot", String.valueOf(slot),
                                                        "item", value.getType().name())));
                                            }
                                        }
                                        case "affinity" -> {
                                            if(args.length>=4) {
                                                if (neko.AffinityMAP.containsKey(args[2])) {
                                                    if (args[3].charAt(0) == '+') {
                                                        try {
                                                            int num = Integer.parseInt(args[3].substring(1));
                                                            neko.AffinityMAP.compute(args[2], (k, current) -> current + num);
                                                        } catch (NumberFormatException e) {
                                                            sender.sendMessage(LangManager.get("input_number"));
                                                        }
                                                    } else if (args[3].charAt(0) == '-') {
                                                        try {
                                                            int num = Integer.parseInt(args[3].substring(1));
                                                            neko.AffinityMAP.compute(args[2], (k, current) -> current - num);
                                                        } catch (NumberFormatException e) {
                                                            sender.sendMessage(LangManager.get("input_number"));
                                                        }
                                                    } else {
                                                        try {
                                                            int num = Integer.parseInt(args[3]);
                                                            neko.AffinityMAP.put(args[2], num);
                                                        } catch (NumberFormatException e) {
                                                            sender.sendMessage(LangManager.get("input_number"));
                                                        }
                                                    }
                                                    sender.sendMessage(args[2] + ": " + neko.AffinityMAP.get(args[2]));
                                                } else {
                                                    sender.sendMessage(LangManager.get("no_such_player"));
                                                }
                                            }else{
                                                sender.sendMessage(LangManager.get("alter_affinity_usage"));
                                            }
                                        }
                                        default -> sender.sendMessage(Component.text(LangManager.get("unknown_key")));
                                    }saveNeko();

                                    Bukkit.getScheduler().runTaskLater(this,()-> neko.startHumanWander(),10L);
                                    return true;
                                }else{
                                    sender.sendMessage(Component.text(LangManager.get("alter_usage")));
                                }
                            }else {
                                sender.sendMessage(Component.text(LangManager.get("no_permission")));
                            }
                        }
                        case "tpa" -> {
                            if (sender instanceof Player player) {
                                player.sendMessage(Component.text(LangManager.get("form_asking")));

                                NekoChoice(player, LangManager.get("choice_q_tpa"))
                                        .thenAccept(agree -> Bukkit.getScheduler().runTask(this, () -> {
                                            if (agree) {
                                                player.sendMessage(Component.text(LangManager.get("form_agree", "neko", neko.name)));
                                                Location target = neko.getRealLocation();
                                                if (target != null && target.getWorld() != null) {
                                                    player.teleport(target);
                                                    player.sendMessage(Component.text(LangManager.get("teleport_success")));
                                                } else {
                                                    player.sendMessage(Component.text(LangManager.get("neko_missing")));
                                                }
                                            } else {
                                                player.sendMessage(Component.text(LangManager.get("form_refuse", "neko", neko.name)));
                                            }
                                        }));
                            }else{
                                sender.sendMessage(Component.text(LangManager.get("tpa_not_player")));
                            }
                            return true;
                        }
                        case "tpahere" -> {
                            if (sender instanceof Player player) {
                                player.sendMessage(Component.text(LangManager.get("form_asking")));

                                NekoChoice(player, LangManager.get("choice_q_tpahere"))
                                        .thenAccept(agree -> Bukkit.getScheduler().runTask(this, () -> {
                                            if (agree) {
                                                player.sendMessage(Component.text(LangManager.get("form_agree", "neko", neko.name)));
                                                Location target = player.getLocation().clone().add(0.2, 0.2, 0.2);
                                                if (target.getWorld() != null) {
                                                    neko.entity.teleport(target);
                                                    neko.location = target;
                                                    player.sendMessage(Component.text(LangManager.get("teleport_neko_success")));
                                                } else {
                                                    player.sendMessage(Component.text(LangManager.get("neko_missing")));
                                                }
                                            } else {
                                                player.sendMessage(Component.text(LangManager.get("form_refuse", "neko", neko.name)));
                                            }
                                        }));
                            }else{
                                sender.sendMessage(Component.text(LangManager.get("tpa_not_player")));
                            }
                            return true;
                        }
                        case "tp"->{
                            if (sender.hasPermission("neko.alter")) {
                                // 检查猫娘坐标是否存在
                                Location locCat=neko.getRealLocation();
                                if (locCat == null || locCat.getWorld() == null) {
                                    sender.sendMessage(Component.text(LangManager.get("no_location")));
                                    return true;
                                }

                                if (sender instanceof Player player) {
                                    // 如果是玩家：把自己传送到猫娘身边
                                    player.teleport(locCat);
                                    player.sendMessage(Component.text(LangManager.get("teleport_success")));
                                } else {
                                    // 如果是控制台：可以传其他玩家，或者提示
                                    if (args.length >= 2) {
                                        Player target = Bukkit.getPlayer(args[1]);
                                        if (target != null && target.isOnline()) {

                                            target.teleport(locCat);
                                            target.sendMessage(Component.text(LangManager.get("teleport_success")));
                                            sender.sendMessage(Component.text(LangManager.get("teleport_other", "player", target.getName())));
                                        } else {
                                            sender.sendMessage(Component.text(LangManager.get("player_not_found")));
                                        }
                                    } else {
                                        sender.sendMessage(Component.text(LangManager.get("tp_usage")));
                                    }
                                }
                            } else {
                                sender.sendMessage(Component.text(LangManager.get("no_permission")));
                            }
                            return true;
                        }
                        case "cleanup" -> {
                            if (sender.hasPermission("neko.load")) {
                                Memory.cleanup();
                                sender.sendMessage(Component.text(LangManager.get("cleanup_done")));
                            } else {
                                sender.sendMessage(Component.text(LangManager.get("no_permission")));
                            }
                            return true;
                        }
                        case "save"->{
                            if (sender.hasPermission("neko.load")){
                                saveNeko();
                                sender.sendMessage(Component.text(LangManager.get("save_done")));
                            }else {
                                sender.sendMessage(Component.text(LangManager.get("no_permission")));
                            }
                            return true;
                        }
                        case "load"->{
                            if (sender.hasPermission("neko.load")){
                                loadNeko();
                                sender.sendMessage(Component.text(LangManager.get("load_done")));
                            }else {
                                sender.sendMessage(Component.text(LangManager.get("no_permission")));
                            }
                            return true;
                        }
                        case "help" -> {
                            sender.sendMessage(Component.text(LangManager.get("help_chat_hint")));
                            sender.sendMessage(Component.text(LangManager.get("help_affinity")));
                            sender.sendMessage(Component.text(LangManager.get("help_show")));
                            sender.sendMessage(Component.text(LangManager.get("help_form")));
                            sender.sendMessage(Component.text(LangManager.get("help_alter")));
                            sender.sendMessage(Component.text(LangManager.get("help_tpa")));
                            sender.sendMessage(Component.text(LangManager.get("help_tpahere")));
                            sender.sendMessage(Component.text(LangManager.get("help_tp")));
                            sender.sendMessage(Component.text(LangManager.get("help_cleanup")));
                            sender.sendMessage(Component.text(LangManager.get("help_save")));
                            sender.sendMessage(Component.text(LangManager.get("help_load")));

                        }
                        default -> {
                            sender.sendMessage(Component.text(LangManager.get("unknown_command")));
                            return true;

                        }
                    }
                } else {
                    sender.sendMessage(Component.text(LangManager.get("question_meow")));
                }
            } else {
                sender.sendMessage(Component.text(LangManager.get("no_permission")));
            }

        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, Command cmd, @NotNull String alias, String @NotNull [] args){
        List<String> completions=new ArrayList<>();

        if(cmd.getName().equalsIgnoreCase("neko")){
            if(args.length==1){
                completions.add("affinity");
                completions.add("alter");
                completions.add("show");
                completions.add("form");
                completions.add("tpa");
                completions.add("tpahere");
                completions.add("save");
                completions.add("load");
                completions.add("cleanup");
                completions.add("game");
                completions.add("help");
            }else if (args.length == 2 && args[0].equalsIgnoreCase("alter")) {
                completions.add("name");
                completions.add("color");
                completions.add("info");
                completions.add("skin");
                completions.add("welcome");
                completions.add("thinking");
                completions.add("pack");
                completions.add("memory");
                completions.add("memory_save");
                completions.add("memory_vague");

                completions.add("item");
                completions.add("affinity");

            }

        }
        return completions;
    }

    public static void saveNeko() {
        Main plugin = Main.getInstance();

        if (neko == null) {
            plugin.getLogger().warning(LangManager.get("log_neko_missing"));
            return;
        }

        plugin.getConfig().set("name", neko.name);
        plugin.getConfig().set("color", neko.color);
        plugin.getConfig().set("info", neko.info);
        plugin.getConfig().set("form", neko.form);
        plugin.getConfig().set("skin", neko.skin);
        plugin.getConfig().set("welcome", welcome);
        plugin.getConfig().set("thinking", thinking);
        plugin.getConfig().set("pack", pack);
        plugin.getConfig().set("memory", memory);

        plugin.getConfig().set("memory_save", Memory.memory_save);
        plugin.getConfig().set("memory_vague", Memory.memory_vague);

        plugin.getConfig().set("location",neko.getRealLocation());

        plugin.getConfig().set("item.item0", neko.item0);
        plugin.getConfig().set("item.item1", neko.item1);
        plugin.getConfig().set("item.item2", neko.item2);
        plugin.getConfig().set("affinity", null);
        for (Entry<String, Integer> entry : neko.AffinityMAP.entrySet()) {
            plugin.getConfig().set("affinity." + entry.getKey(), entry.getValue());
        }

        plugin.getLogger().info(LangManager.get("log_save_affinity", "count", String.valueOf(neko.AffinityMAP.size())));
        neko.saveMemory();
        plugin.saveConfig();
    }
    public static void loadNeko() {
        Main plugin = Main.getInstance();

        LangManager.load(plugin);

        if (neko != null) {
            neko.releaseChunkTicket(plugin);
            neko.removeNeko();
            neko = null;
        }

        String name = plugin.getConfig().getString("name");
        String color = plugin.getConfig().getString("color");
        String info = plugin.getConfig().getString("info");
        boolean form = plugin.getConfig().getBoolean("form");
        String skin = plugin.getConfig().getString("skin");
        welcome = plugin.getConfig().getBoolean("welcome");
        thinking = plugin.getConfig().getBoolean("thinking");
        pack = plugin.getConfig().getBoolean("pack");
        memory = plugin.getConfig().getString("memory");
        int memorySave = plugin.getConfig().getInt("memory_save");
        int memoryVague = plugin.getConfig().getInt("memory_vague");

        API_ = plugin.getConfig().getString("ai.AI_api");
        URL_ = plugin.getConfig().getString("ai.AI_url");
        MODEL_ = plugin.getConfig().getString("ai.AI_model");

        Location location = plugin.getConfig().getLocation("location");
        if (location == null || location.getWorld() == null) {
            location = Bukkit.getWorlds().get(0).getSpawnLocation();
        }

        // 好感度
        Map<String, Integer> aff = new ConcurrentHashMap<>();
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("affinity");
        if (section == null) {
            plugin.getLogger().info(LangManager.get("log_affinity_no_data"));
        } else {
            for (String key : section.getKeys(false)) {
                aff.put(key, section.getInt(key));
            }
        }

        Memory.memory_vague = memoryVague;
        Memory.memory_save = memorySave;

        plugin.getLogger().info(LangManager.get("log_load_config_header"));
        plugin.getLogger().info(LangManager.get("log_load_name", "value", String.valueOf(name)));
        plugin.getLogger().info(LangManager.get("log_load_color", "value", String.valueOf(color)));
        plugin.getLogger().info(LangManager.get("log_load_info", "value", String.valueOf(info)));
        plugin.getLogger().info(LangManager.get("log_load_form", "value", String.valueOf(form)));
        plugin.getLogger().info(LangManager.get("log_load_skin", "value", String.valueOf(skin)));
        plugin.getLogger().info(LangManager.get("log_load_welcome", "value", String.valueOf(welcome)));
        plugin.getLogger().info(LangManager.get("log_load_thinking", "value", String.valueOf(thinking)));
        plugin.getLogger().info(LangManager.get("log_load_memory", "value", String.valueOf(memory)));
        plugin.getLogger().info(LangManager.get("log_load_pack", "value", String.valueOf(pack)));
        plugin.getLogger().info(LangManager.get("log_load_memory_save", "value", String.valueOf(memorySave)));
        plugin.getLogger().info(LangManager.get("log_load_memory_vague", "value", String.valueOf(memoryVague)));

        if (pack) {
            ItemStack item0 = plugin.getConfig().getItemStack("item.item0");
            ItemStack item1 = plugin.getConfig().getItemStack("item.item1");
            ItemStack item2 = plugin.getConfig().getItemStack("item.item2");
            neko = new Neko(plugin, name, color, info, form,skin, aff, location, item0, item1, item2);
        } else {
            neko = new Neko(plugin, name, color, info, form,skin, aff, location, null, null, null);
        }
        plugin.getLogger().info(LangManager.get("log_load_affinity", "count", String.valueOf(neko.AffinityMAP.size())));

        neko.saveMemory();

        neko.killAllNekoEntities();

        if (CitizensHook.isAvailable()) {
            try {
                int n = CitizensHook.removeNekoNpcs();
                if (n > 0) plugin.getLogger().info(LangManager.get("log_clean_citizens_load", "count", String.valueOf(n)));
            } catch (Throwable t) {
                plugin.getLogger().warning(LangManager.get("log_clean_citizens_load_fail", "error", t.getMessage()));
            }
        }

// 清理完成后再生成
        neko.updateChunkTicket(plugin);
        neko.spawnEntity();
    }

    public CompletableFuture<Boolean> NekoChoice(Player player, String q) {
        if (neko == null || ai == null) {
            getLogger().warning(LangManager.get("log_choice_not_ready"));
            return CompletableFuture.completedFuture(false);
        }
        if (!Memory.isRemote() && Memory.memoryYML == null) {
            getLogger().warning(LangManager.get("log_choice_memory_not_ready"));
            return CompletableFuture.completedFuture(false);
        }

        String playerName = player.getName();

        // 好感度
        int aff = neko.AffinityMAP.getOrDefault(playerName, 0);
        if (!neko.AffinityMAP.containsKey(playerName)) {
            neko.AffinityMAP.put(playerName, 0);
        }

        // 记忆
        StringBuilder saveText = new StringBuilder();
        saveText.append(LangManager.get("mem_affinity_current", "player", playerName, "aff", String.valueOf(aff))).append("\n");

        String today = LocalDate.now()
                .format(DateTimeFormatter.ofPattern("yyyy/M/d"));
        List<SaveItem> todayItems = Memory.query(today);

        List<SaveItem> recentItems = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();

        for (SaveItem item : todayItems) {
            try {
                String[] parts = item.time().split("/");
                int y = Integer.parseInt(parts[0]);
                int mo = Integer.parseInt(parts[1]);
                int d = Integer.parseInt(parts[2]);
                int h = Integer.parseInt(parts[3]);
                int mi = Integer.parseInt(parts[4]);

                LocalDateTime itemTime = LocalDateTime.of(y, mo, d, h, mi);
                long minutesDiff = ChronoUnit.MINUTES.between(itemTime, now);

                if (minutesDiff <= 8) {
                    recentItems.add(item);
                }
            } catch (Exception ignored) {}
        }

        recentItems.sort(Comparator.comparing(SaveItem::time));

        if (recentItems.size() > 30) {
            recentItems = recentItems.subList(recentItems.size() - 30, recentItems.size());
        }
        if (recentItems.isEmpty()) {
            saveText.append(LangManager.get("mem_recent_none")).append("\n");
        }

        for (SaveItem item : recentItems) {
            saveText.append(LangManager.get("mem_line",
                    "time", item.time(),
                    "player", item.player(),
                    "msg", item.message(),
                    "neko", neko.name,
                    "reply", item.reply())).append("\n");
        }

        if(thinking)
           Bukkit.getConsoleSender().sendMessage(LangManager.get("debug_memory", "content", saveText.toString()));
        return ai.chatAsync(LangManager.get("prompt_choice", "player", playerName, "q", q, "save", saveText.toString()))
                .thenApply(reply -> {
                    if (reply == null || reply.isBlank()) {
                        return false;
                    }
                    String cleaned = reply.trim().toUpperCase();
                    Bukkit.getConsoleSender().sendMessage(LangManager.get("debug_reply", "content", reply));
                    Bukkit.getScheduler().runTask(Main.getInstance(), () -> Memory.add(playerName, LangManager.get("mem_choice_request", "player", playerName, "q", q), reply, 0));
                    return cleaned.startsWith("Y");
                })
                .exceptionally(ex -> {
                    ex.printStackTrace();
                    return false; // 出错视为拒绝
                });
    }


}
