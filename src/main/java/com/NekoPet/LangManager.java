package com.NekoPet;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class LangManager {
    private static YamlConfiguration lang;
    private static String locale = "zh_CN";

    public static void load(Main plugin) {
        locale = plugin.getConfig().getString("language", "zh_CN");
        if (locale == null || locale.isBlank()) locale = "zh_CN";

        // 以 jar 内置默认值为底，再让磁盘文件覆盖（保留玩家自定义翻译，同时补齐新增 key）
        YamlConfiguration merged = loadBundled(plugin, locale);
        if (merged == null) merged = new YamlConfiguration();

        try {
            File file = new File(plugin.getDataFolder(), "lang/" + locale + ".yml");
            if (!file.exists()) {
                plugin.saveResource("lang/" + locale + ".yml", false);
            }
            if (file.exists()) {
                YamlConfiguration disk = YamlConfiguration.loadConfiguration(file);
                for (String key : disk.getKeys(true)) {
                    merged.set(key, disk.get(key));
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("[LangManager] Failed to read lang/" + locale + ".yml: " + e.getMessage());
        }

        // 仍不完整（本地语言文件缺失或为空）时回退 en_US 内置
        if (merged.getKeys(true).isEmpty() || !merged.contains("neko.chat_prefix")) {
            YamlConfiguration fallback = loadBundled(plugin, "en_US");
            if (fallback != null) {
                for (String key : fallback.getKeys(true)) {
                    merged.set(key, fallback.get(key));
                }
                locale = "en_US";
            }
        }

        lang = merged;
    }

    /** 从 jar 内读取内置语言默认值；不存在返回 null */
    private static YamlConfiguration loadBundled(Main plugin, String locale) {
        try (InputStream in = plugin.getResource("lang/" + locale + ".yml")) {
            if (in == null) return null;
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return null;
        }
    }

    public static String getLocale() {
        return locale;
    }

    public static String get(String key) {
        if (lang == null) return "neko." + key;
        return lang.getString("neko." + key, "neko." + key);
    }

    public static String get(String key, String... args) {
        String msg = get(key);
        for (int i = 0; i + 1 < args.length; i += 2) {
            msg = msg.replace("%" + args[i] + "%", args[i + 1]);
        }
        return msg;
    }
}
