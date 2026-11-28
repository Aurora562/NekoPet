package com.NekoPet.Memory;

import com.NekoPet.LangManager;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static com.NekoPet.Main.neko;

public class Memory {

    public static int memory_save, memory_vague;

    private static JavaPlugin plugin;
    private static File file;
    public static YamlConfiguration memoryYML;

    // 联网相关
    private static String apiUrl = null;
    private static String nekoName = "Neko";
    private static final String AUTH_TOKEN = "neko_plugin_memory";
    private static final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private static final Gson gson = new Gson();
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy/M/d");

    public static void init(JavaPlugin plugin, String nekoName, String memoryConfig) {
        Memory.plugin = plugin;
        Memory.nekoName = nekoName;
        setMemoryConfig(memoryConfig);
    }

    public static void setMemoryConfig(String memoryConfig) {
        Memory.apiUrl = null;
        Memory.file = null;
        Memory.memoryYML = null;

        if (memoryConfig != null && !memoryConfig.equals("0") && memoryConfig.startsWith("http")) {
            Memory.apiUrl = memoryConfig;
            plugin.getLogger().info(LangManager.get("memory_remote_mode", "url", apiUrl));
            return;
        }

        File memoryDir = new File(plugin.getDataFolder(), "Memory");
        if (!memoryDir.exists()) memoryDir.mkdirs();

        String safeName = (nekoName == null || nekoName.isEmpty()) ? "Neko" : nekoName;
        Memory.file = new File(memoryDir, safeName + ".yml");

        if (!file.exists()) {
            try {
                file.createNewFile();
                plugin.getLogger().info(LangManager.get("memory_created_file", "file", file.getName()));
            } catch (IOException e) {
                plugin.getLogger().warning(LangManager.get("memory_create_file_fail", "file", safeName + ".yml", "error", e.getMessage()));
            }
        }

        memoryYML = YamlConfiguration.loadConfiguration(file);
        plugin.getLogger().info(LangManager.get("memory_local_mode", "path", file.getPath()));
    }

    public static void updateNekoName(String newName) {
        Memory.nekoName = newName;
        plugin.getLogger().info(LangManager.get("memory_name_updated", "name", newName));
    }

    // =========================================================
    // 发送 HTTP 请求
    // =========================================================
    private static JsonObject sendRequest(String action, Map<String, Object> extra) {
        try {
            JsonObject body = new JsonObject();
            body.addProperty("action", action);
            body.addProperty("neko", nekoName);
            if (extra != null) {
                for (Map.Entry<String, Object> entry : extra.entrySet()) {
                    Object val = entry.getValue();
                    if (val instanceof Number) body.addProperty(entry.getKey(), (Number) val);
                    else if (val instanceof Boolean) body.addProperty(entry.getKey(), (Boolean) val);
                    else body.addProperty(entry.getKey(), String.valueOf(val));
                }
            }

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(apiUrl))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("X-Auth-Token", AUTH_TOKEN)
                    .timeout(Duration.ofSeconds(30))
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                plugin.getLogger().warning(LangManager.get("memory_request_fail", "status", String.valueOf(response.statusCode()), "body", response.body()));
                return null;
            }
            return gson.fromJson(response.body(), JsonObject.class);
        } catch (Exception e) {
            plugin.getLogger().warning(LangManager.get("memory_request_error", "error", e.getMessage()));
            return null;
        }
    }

    // =========================================================
    // 基础 CRUD
    // =========================================================
    public static void add(String playerName, String message, String reply, int affinity) {
        if (apiUrl != null) {
            Map<String, Object> extra = new HashMap<>();
            extra.put("player", playerName);
            extra.put("message", message);
            extra.put("reply", reply);
            extra.put("affinity", affinity);
            sendRequest("add", extra);
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        String date = now.format(DATE_FMT);
        String hour = String.valueOf(now.getHour());
        String minute = String.valueOf(now.getMinute());

        String basePath = "save." + date + "." + hour + "." + minute;
        ConfigurationSection minuteSection = memoryYML.getConfigurationSection(basePath);
        int index = 1;
        if (minuteSection != null) index = minuteSection.getKeys(false).size() + 1;

        String path = basePath + "." + index;
        memoryYML.set(path + ".player", playerName);
        memoryYML.set(path + ".message", message);
        memoryYML.set(path + ".reply", reply);
        memoryYML.set(path + ".affinity", (affinity >= 0 ? "+" : "") + affinity);
        saveToFile();
    }

    public static List<SaveItem> query(String path) {
        List<SaveItem> result = new ArrayList<>();

        if (apiUrl != null) {
            Map<String, Object> extra = new HashMap<>();
            extra.put("path", path);
            JsonObject response = sendRequest("query", extra);
            if (response != null && response.has("items")) {
                JsonArray items = response.getAsJsonArray("items");
                for (int i = 0; i < items.size(); i++) {
                    JsonObject item = items.get(i).getAsJsonObject();
                    result.add(new SaveItem(
                            item.get("time").getAsString(), item.get("player").getAsString(),
                            item.get("message").getAsString(), item.get("reply").getAsString(),
                            item.get("affinity").getAsString()
                    ));
                }
            }
            return result;
        }

        if (path == null || path.isEmpty()) return result;
        long slashCount = path.chars().filter(c -> c == '/').count();

        if (slashCount == 2) {
            ConfigurationSection dateSection = memoryYML.getConfigurationSection("save." + path);
            if (dateSection == null) return result;
            for (String hour : dateSection.getKeys(false)) {
                ConfigurationSection hourSection = dateSection.getConfigurationSection(hour);
                if (hourSection == null) continue;
                for (String minute : hourSection.getKeys(false)) {
                    ConfigurationSection minuteSection = hourSection.getConfigurationSection(minute);
                    if (minuteSection == null) continue;
                    for (String index : minuteSection.getKeys(false)) {
                        ConfigurationSection item = minuteSection.getConfigurationSection(index);
                        if (item != null) result.add(toSaveItem(item, path + "/" + hour + "/" + minute + "/" + index));
                    }
                }
            }
        } else if (slashCount == 3) {
            ConfigurationSection hourSection = memoryYML.getConfigurationSection("save." + path);
            if (hourSection == null) return result;
            for (String minute : hourSection.getKeys(false)) {
                ConfigurationSection minuteSection = hourSection.getConfigurationSection(minute);
                if (minuteSection == null) continue;
                for (String index : minuteSection.getKeys(false)) {
                    ConfigurationSection item = minuteSection.getConfigurationSection(index);
                    if (item != null) result.add(toSaveItem(item, path + "/" + minute + "/" + index));
                }
            }
        } else if (slashCount == 4) {
            ConfigurationSection minuteSection = memoryYML.getConfigurationSection("save." + path);
            if (minuteSection == null) return result;
            for (String index : minuteSection.getKeys(false)) {
                ConfigurationSection item = minuteSection.getConfigurationSection(index);
                if (item != null) result.add(toSaveItem(item, path + "/" + index));
            }
        } else if (slashCount == 5) {
            ConfigurationSection item = memoryYML.getConfigurationSection("save." + path);
            if (item != null) result.add(toSaveItem(item, path));
        }
        return result;
    }

    public static void removeByPath(String path) {
        if (apiUrl != null) {
            Map<String, Object> extra = new HashMap<>();
            extra.put("path", path);
            sendRequest("remove", extra);
            return;
        }
        if (path == null || path.isEmpty()) return;
        memoryYML.set("save." + path, null);
        saveToFile();
    }

    private static SaveItem toSaveItem(ConfigurationSection item, String time) {
        return new SaveItem(time, item.getString("player", "?"),
                item.getString("message", ""), item.getString("reply", ""), item.getString("affinity", "0"));
    }

    public static void addVague(String key, String playerName, String content) {
        if (apiUrl != null) {
            Map<String, Object> extra = new HashMap<>();
            extra.put("key", key);
            extra.put("player", playerName);
            extra.put("content", content);
            sendRequest("addVague", extra);
            return;
        }

        String path = "vague." + key + "." + playerName;
        if (memoryYML.getConfigurationSection(path) == null && !memoryYML.isList(path)) {
            memoryYML.set(path, new ArrayList<String>());
        }
        List<String> list = memoryYML.getStringList(path);
        list.add(content);
        memoryYML.set(path, list);
        saveToFile();
    }

    public static Map<String, Map<String, List<String>>> getVague() {
        Map<String, Map<String, List<String>>> result = new LinkedHashMap<>();

        if (apiUrl != null) {
            JsonObject response = sendRequest("getVague", null);
            if (response != null && response.has("vague")) {
                JsonObject vagueObj = response.getAsJsonObject("vague");
                for (String timeKey : vagueObj.keySet()) {
                    JsonObject playersObj = vagueObj.getAsJsonObject(timeKey);
                    Map<String, List<String>> playerMap = new LinkedHashMap<>();
                    for (String playerName : playersObj.keySet()) {
                        JsonArray arr = playersObj.getAsJsonArray(playerName);
                        List<String> list = new ArrayList<>();
                        for (int i = 0; i < arr.size(); i++) list.add(arr.get(i).getAsString());
                        playerMap.put(playerName, list);
                    }
                    result.put(timeKey, playerMap);
                }
            }
            return result;
        }

        ConfigurationSection vagueSection = memoryYML.getConfigurationSection("vague");
        if (vagueSection == null) return result;
        for (String timeKey : vagueSection.getKeys(false)) {
            ConfigurationSection timeSection = vagueSection.getConfigurationSection(timeKey);
            if (timeSection == null) continue;
            Map<String, List<String>> playerMap = new LinkedHashMap<>();
            for (String playerName : timeSection.getKeys(false)) {
                playerMap.put(playerName, timeSection.getStringList(playerName));
            }
            result.put(timeKey, playerMap);
        }
        return result;
    }

    public static void removeVague(String key, String playerName, String content) {
        if (apiUrl != null) {
            Map<String, Object> extra = new HashMap<>();
            extra.put("key", key);
            extra.put("player", playerName);
            extra.put("content", content == null ? "" : content);
            sendRequest("removeVague", extra);
            return;
        }

        String path = "vague." + key + "." + playerName;
        List<String> list = memoryYML.getStringList(path);
        list.remove(content);
        if (list.isEmpty()) {
            memoryYML.set(path, null);
            ConfigurationSection timeSection = memoryYML.getConfigurationSection("vague." + key);
            if (timeSection != null && timeSection.getKeys(false).isEmpty()) {
                memoryYML.set("vague." + key, null);
            }
        } else {
            memoryYML.set(path, list);
        }
        saveToFile();
    }

    public static void saveToFile() {
        if (apiUrl != null || memoryYML == null) return;
        try {
            memoryYML.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning(LangManager.get("memory_save_fail", "error", e.getMessage()));
        }
    }

    public static boolean isRemote() {
        return apiUrl != null;
    }

    // =========================================================
    // 清理与 AI 总结
    // =========================================================

    public static void cleanup() {
        if (apiUrl != null) {
            // 联网模式：发请求给 PHP 去处理清理（或者 PHP 有定时任务自己跑）
            Map<String, Object> extra = new HashMap<>();
            extra.put("memory_save", memory_save);
            extra.put("memory_vague", memory_vague);
            JsonObject response = sendRequest("cleanup", extra);
            if (response != null && response.has("deletedSave")) {
                int deletedSave = response.get("deletedSave").getAsInt();
                int deletedVague = response.get("deletedVague").getAsInt();
                if (deletedSave > 0 || deletedVague > 0) {
                    plugin.getLogger().info(LangManager.get("memory_remote_cleaned", "save", String.valueOf(deletedSave), "vague", String.valueOf(deletedVague)));
                }
            }
            return;
        }
        cleanupSaveLocal();
        cleanupVagueLocal();
        removeEmptyNodes();
    }

    private static void cleanupSaveLocal() {
        if (memory_save <= 0) return;

        ConfigurationSection saveSection = memoryYML.getConfigurationSection("save");
        if (saveSection == null) return;

        LocalDateTime now = LocalDateTime.now();

        // 按小时分组收集过期记录
        Map<String, List<Map<String, String>>> expiredGroups = new LinkedHashMap<>();
        // 收集要删除的具体路径
        List<String> pathsToDelete = new ArrayList<>();

        for (String date : saveSection.getKeys(false)) {
            ConfigurationSection dateSection = saveSection.getConfigurationSection(date);
            if (dateSection == null) continue;

            for (String hour : dateSection.getKeys(false)) {
                ConfigurationSection hourSection = dateSection.getConfigurationSection(hour);
                if (hourSection == null) continue;

                for (String minute : hourSection.getKeys(false)) {
                    ConfigurationSection minuteSection = hourSection.getConfigurationSection(minute);
                    if (minuteSection == null) continue;

                    for (String index : minuteSection.getKeys(false)) {
                        ConfigurationSection item = minuteSection.getConfigurationSection(index);
                        if (item == null) continue;

                        try {
                            String[] parts = date.split("/");
                            LocalDateTime itemTime = LocalDateTime.of(
                                    Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                                    Integer.parseInt(hour), Integer.parseInt(minute)
                            );
                            long minutesDiff = java.time.temporal.ChronoUnit.MINUTES.between(itemTime, now);

                            if (minutesDiff > memory_save * 60L) {
                                String path = "save." + date + "." + hour + "." + minute + "." + index;
                                pathsToDelete.add(path);

                                Map<String, String> record = new HashMap<>();
                                record.put("player", item.getString("player", "?"));
                                record.put("msg", item.getString("message", ""));
                                record.put("rep", item.getString("reply", ""));
                                record.put("date", date);
                                record.put("hour", hour);
                                expiredGroups.computeIfAbsent(date + "/" + hour, k -> new ArrayList<>()).add(record);
                            }
                        } catch (Exception ignored) {}
                    }
                }
            }
        }

        if (pathsToDelete.isEmpty()) return;

        // 1. 先删除本地文件里的过期节点
        for (String path : pathsToDelete) memoryYML.set(path, null);

        // 2. 清理空壳节点 (这就是你之前留下大量 {} 的原因)
        for (String date : saveSection.getKeys(false)) {
            ConfigurationSection dateSec = saveSection.getConfigurationSection(date);
            if (dateSec == null) continue;
            for (String hour : dateSec.getKeys(false)) {
                ConfigurationSection hourSec = dateSec.getConfigurationSection(hour);
                if (hourSec == null) continue;
                for (String minute : hourSec.getKeys(false)) {
                    ConfigurationSection minSec = hourSec.getConfigurationSection(minute);
                    // 如果这个分钟下没有任何记录了，删掉这个分钟
                    if (minSec != null && minSec.getKeys(false).isEmpty()) {
                        dateSec.set(minute, null);
                    }
                }
                // 如果这个小时下没有任何分钟了，删掉这个小时
                if (hourSec.getKeys(false).isEmpty()) {
                    dateSec.set(hour, null);
                }
            }
            // 如果这一天什么都没有了，删掉这天
            if (dateSec.getKeys(false).isEmpty()) {
                saveSection.set(date, null);
            }
        }
        saveToFile();
        plugin.getLogger().info(LangManager.get("memory_cleaned_records", "count", String.valueOf(pathsToDelete.size())));

        // 3. 异步调 AI 总结
        if (com.NekoPet.Main.ai == null) {
            fallbackToVague(expiredGroups);
            return;
        }

        for (Map.Entry<String, List<Map<String, String>>> entry : expiredGroups.entrySet()) {
            String timeKey = entry.getKey(); // 例如 2026/10/18/17
            List<Map<String, String>> records = entry.getValue();

            StringBuilder prompt = new StringBuilder(LangManager.get("prompt_memory_summary"));
            for (Map<String, String> r : records) {
                prompt.append(LangManager.get("prompt_memory_summary_player", "player", r.get("player"), "msg", r.get("msg"))).append("\n");
                prompt.append(LangManager.get("prompt_memory_summary_reply", "neko", neko.name, "reply", r.get("rep"))).append("\n");
            }

            com.NekoPet.Main.ai.chatAsync(prompt.toString()).thenAccept(summary -> {
                String finalSummary = (summary == null || summary.isBlank()) ? LangManager.get("mem_summary_fallback") : summary;

                // 回到主线程操作 YAML 和网络请求
                Bukkit.getScheduler().runTask(plugin, () -> {
                    Set<String> players = new HashSet<>();
                    for (Map<String, String> r : records) players.add(r.get("player"));

                    for (String pName : players) {
                        addVague(timeKey, pName, finalSummary); // 调 addVague 会自动区分本地还是联网存
                    }
                    plugin.getLogger().info(LangManager.get("memory_summary_done"));
                });
            }).exceptionally(ex -> {
                plugin.getLogger().warning(LangManager.get("memory_summary_fail", "error", ex.getMessage()));
                fallbackToVague(expiredGroups);
                return null;
            });
        }
    }

    public static void removeEmptyNodes() {
        if (memoryYML == null) return;
        ConfigurationSection saveSection = memoryYML.getConfigurationSection("save");
        if (saveSection == null) return;

        for (String date : saveSection.getKeys(false)) {
            ConfigurationSection dateSec = saveSection.getConfigurationSection(date);
            if (dateSec == null) continue;
            for (String hour : dateSec.getKeys(false)) {
                ConfigurationSection hourSec = dateSec.getConfigurationSection(hour);
                if (hourSec == null) continue;
                for (String minute : hourSec.getKeys(false)) {
                    ConfigurationSection minSec = hourSec.getConfigurationSection(minute);
                    // 如果这个分钟下没有任何内容，删掉它
                    if (minSec != null && minSec.getKeys(false).isEmpty()) {
                        hourSec.set(minute, null);
                    }
                }
                // 如果这个小时下没有任何分钟了，删掉它
                if (hourSec.getKeys(false).isEmpty()) {
                    dateSec.set(hour, null);
                }
            }
            // 如果这一天什么都没有了，删掉这天
            if (dateSec.getKeys(false).isEmpty()) {
                saveSection.set(date, null);
            }
        }
        saveToFile();
    }

    /**
     * 兜底：AI 挂了直接用原话拼接
     */
    private static void fallbackToVague(Map<String, List<Map<String, String>>> expiredGroups) {
        for (Map.Entry<String, List<Map<String, String>>> entry : expiredGroups.entrySet()) {
            String timeKey = entry.getKey();
            for (Map<String, String> r : entry.getValue()) {
                String pName = r.get("player");
                String content = LangManager.get("mem_conversation_line", "player", pName, "msg", r.get("msg"), "neko", neko.name, "reply", r.get("rep"));
                addVague(timeKey, pName, content);
            }
        }
    }

    private static void cleanupVagueLocal() {
        if (memory_vague <= 0) return;

        ConfigurationSection vagueSection = memoryYML.getConfigurationSection("vague");
        if (vagueSection == null) return;

        LocalDateTime now = LocalDateTime.now();
        List<String> toDelete = new ArrayList<>();

        for (String timeKey : vagueSection.getKeys(false)) {
            String[] parts = timeKey.split("/");
            if (parts.length != 4) continue;
            try {
                LocalDateTime itemTime = LocalDateTime.of(
                        Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]), Integer.parseInt(parts[3]), 0
                );
                long hoursDiff = java.time.temporal.ChronoUnit.HOURS.between(itemTime, now);
                if (hoursDiff > memory_vague * 24L) toDelete.add("vague." + timeKey);
            } catch (NumberFormatException ignored) {}
        }

        for (String path : toDelete) memoryYML.set(path, null);

        if (!toDelete.isEmpty()) {
            saveToFile();
            plugin.getLogger().info(LangManager.get("memory_cleaned_vague", "count", String.valueOf(toDelete.size())));
        }
    }
}