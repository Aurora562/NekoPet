package com.NekoPet;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

public class AI {

    // 直连 DeepSeek 的地址
    private final String apiKey;
    private final String AI_URL;
    private final String MODEL;

    // 网站专用 token
    private static final String AUTH_TOKEN = "neko_plugin_ai";


    private final HttpClient httpClient;
    private final boolean useServer;

    public AI(String apiKey,String  URL,String Model) {
        this.apiKey = apiKey;
        this.AI_URL=URL;
        this.MODEL=Model;
        this.useServer = apiKey != null && apiKey.startsWith("http");
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public String getApiKey()
    {
        return apiKey;
    }

    public boolean isUseServer() {
        return useServer;
    }

    public CompletableFuture<String> chatAsync(String userMessage) {
        if (useServer) {
            return chatViaServer(userMessage);
        } else {
            return chatViaDeepSeek(userMessage);
        }
    }

    // =========================================================
    // 直连 AI
    // =========================================================
    private CompletableFuture<String> chatViaDeepSeek(String userMessage) {
        String jsonBody = """
                {
                    "model": "%s",
                    "messages": [
                        {"role": "user", "content": "%s"}
                    ]
                }
                """.formatted(MODEL, escapeJson(userMessage));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(AI_URL + "/chat/completions"))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .timeout(Duration.ofSeconds(60))
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        throw new RuntimeException(LangManager.get("ai_deepseek_fail",
                                "status", String.valueOf(response.statusCode()), "body", response.body()));
                    }
                    return extractContent(response.body());
                });
    }

    // =========================================================
    // 走 PHP 网站
    // =========================================================
    private CompletableFuture<String> chatViaServer(String userMessage) {
        String jsonBody = """
                {"prompt": "%s"}
                """.formatted(escapeJson(userMessage));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(apiKey))   // apiKey 本身就是 URL
                .header("Content-Type", "application/json")
                .header("X-Auth-Token", AUTH_TOKEN)
                .timeout(Duration.ofSeconds(60))
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        throw new RuntimeException(LangManager.get("ai_server_fail",
                                "status", String.valueOf(response.statusCode()), "body", response.body()));
                    }
                    return extractReplyFromServer(response.body());
                });
    }

    // =========================================================
    // 解析工具
    // =========================================================

    /**
     * 解析直连 DeepSeek 的返回
     * 格式：{"choices":[{"message":{"content":"..."}}]}
     */
    private String extractContent(String json) {
        String key = "\"content\":\"";
        int start = json.indexOf(key);
        if (start == -1) return json;
        start += key.length();
        int end = json.indexOf("\"", start);
        while (end != -1 && json.charAt(end - 1) == '\\') {
            end = json.indexOf("\"", end + 1);
        }
        return unescapeJson(json.substring(start, end));
    }

    /**
     * 解析网站返回的 JSON
     * 格式：{"ok":true,"reply":"..."}
     */
    private String extractReplyFromServer(String json) {
        if (!json.contains("\"ok\":true") && !json.contains("\"ok\": true")) {
            throw new RuntimeException(LangManager.get("ai_server_reply_fail", "body", json));
        }
        String key = "\"reply\":\"";
        int start = json.indexOf(key);
        if (start == -1) return json;
        start += key.length();
        int end = json.indexOf("\"", start);
        while (end != -1 && json.charAt(end - 1) == '\\') {
            end = json.indexOf("\"", end + 1);
        }
        return unescapeJson(json.substring(start, end));
    }

    /**
     * 把 JSON 字符串里的转义还原成普通字符串
     */
    private String unescapeJson(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(++i);
                switch (next) {
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    default -> sb.append(next);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * 把字符串转义成 可以放进 JSON 的形式
     */
    private String escapeJson(String s) {
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}