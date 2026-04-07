package io.jenkins.cli.config;

import io.jenkins.cli.context.ContextConfig;
import io.jenkins.cli.context.ServerContext;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads and writes the Jenkins CLI context configuration as JSON.
 * <p>
 * Uses a minimal hand-rolled JSON serializer to avoid pulling in external
 * JSON libraries that cause issues with GraalVM native-image.
 */
public class ConfigStore {

    private final Path configPath;

    public ConfigStore() {
        var override = System.getenv("JENKINS_CONFIG");
        if (override != null && !override.isEmpty()) {
            this.configPath = Paths.get(override);
        } else {
            this.configPath = Paths.get(System.getProperty("user.home"), ".config", "jenkins", "config.json");
        }
    }

    public ConfigStore(Path configPath) {
        this.configPath = configPath;
    }

    public boolean configExists() {
        return Files.exists(configPath);
    }

    public Path getConfigPath() {
        return configPath;
    }

    public ContextConfig load() {
        try {
            var json = Files.readString(configPath);
            return parse(json);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read config: " + configPath, e);
        }
    }

    public void save(ContextConfig config) {
        try {
            Files.createDirectories(configPath.getParent());
            Files.writeString(configPath, serialize(config));
        } catch (IOException e) {
            throw new RuntimeException("Failed to write config: " + configPath, e);
        }
    }

    static ContextConfig parse(String json) {
        var config = new ContextConfig();
        var root = parseObject(json.trim(), new int[]{0});
        config.setCurrentContext((String) root.get("current-context"));

        if (root.get("contexts") instanceof List<?> rawList) {
            var contexts = new ArrayList<ServerContext>();
            for (var item : rawList) {
                if (item instanceof Map<?, ?> raw) {
                    @SuppressWarnings("unchecked")
                    var map = (Map<String, Object>) raw;
                    contexts.add(new ServerContext(
                            (String) map.get("name"),
                            (String) map.get("url"),
                            (String) map.get("user"),
                            (String) map.get("token"),
                            (String) map.get("mode")
                    ));
                }
            }
            config.setContexts(contexts);
        }
        return config;
    }

    static String serialize(ContextConfig config) {
        var sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"current-context\": ").append(jsonString(config.getCurrentContext())).append(",\n");
        sb.append("  \"contexts\": [");
        var contexts = config.getContexts();
        for (int i = 0; i < contexts.size(); i++) {
            var c = contexts.get(i);
            if (i > 0) sb.append(",");
            sb.append("\n    {\n");
            sb.append("      \"name\": ").append(jsonString(c.name())).append(",\n");
            sb.append("      \"url\": ").append(jsonString(c.url())).append(",\n");
            sb.append("      \"user\": ").append(jsonString(c.user())).append(",\n");
            sb.append("      \"token\": ").append(jsonString(c.token()));
            if (c.mode() != null) {
                sb.append(",\n      \"mode\": ").append(jsonString(c.mode()));
            }
            sb.append("\n    }");
        }
        if (!contexts.isEmpty()) sb.append("\n  ");
        sb.append("]\n}\n");
        return sb.toString();
    }

    private static String jsonString(String value) {
        if (value == null) return "null";
        var sb = new StringBuilder("\"");
        for (var c : value.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        sb.append("\"");
        return sb.toString();
    }

    // Minimal recursive-descent JSON parser — supports objects, arrays, strings, null, booleans
    private static Map<String, Object> parseObject(String json, int[] pos) {
        var map = new LinkedHashMap<String, Object>();
        skipWhitespace(json, pos);
        expect(json, pos, '{');
        skipWhitespace(json, pos);
        if (pos[0] < json.length() && json.charAt(pos[0]) == '}') {
            pos[0]++;
            return map;
        }
        while (true) {
            skipWhitespace(json, pos);
            var key = parseString(json, pos);
            skipWhitespace(json, pos);
            expect(json, pos, ':');
            skipWhitespace(json, pos);
            var value = parseValue(json, pos);
            map.put(key, value);
            skipWhitespace(json, pos);
            if (pos[0] < json.length() && json.charAt(pos[0]) == ',') {
                pos[0]++;
            } else {
                break;
            }
        }
        skipWhitespace(json, pos);
        expect(json, pos, '}');
        return map;
    }

    private static List<Object> parseArray(String json, int[] pos) {
        var list = new ArrayList<Object>();
        expect(json, pos, '[');
        skipWhitespace(json, pos);
        if (pos[0] < json.length() && json.charAt(pos[0]) == ']') {
            pos[0]++;
            return list;
        }
        while (true) {
            skipWhitespace(json, pos);
            list.add(parseValue(json, pos));
            skipWhitespace(json, pos);
            if (pos[0] < json.length() && json.charAt(pos[0]) == ',') {
                pos[0]++;
            } else {
                break;
            }
        }
        skipWhitespace(json, pos);
        expect(json, pos, ']');
        return list;
    }

    private static Object parseValue(String json, int[] pos) {
        skipWhitespace(json, pos);
        var c = json.charAt(pos[0]);
        if (c == '"') return parseString(json, pos);
        if (c == '{') return parseObject(json, pos);
        if (c == '[') return parseArray(json, pos);
        if (json.startsWith("null", pos[0])) { pos[0] += 4; return null; }
        if (json.startsWith("true", pos[0])) { pos[0] += 4; return Boolean.TRUE; }
        if (json.startsWith("false", pos[0])) { pos[0] += 5; return Boolean.FALSE; }
        throw new RuntimeException("Unexpected character at position " + pos[0] + ": " + c);
    }

    private static String parseString(String json, int[] pos) {
        expect(json, pos, '"');
        var sb = new StringBuilder();
        while (pos[0] < json.length()) {
            var c = json.charAt(pos[0]++);
            if (c == '"') return sb.toString();
            if (c == '\\') {
                var next = json.charAt(pos[0]++);
                switch (next) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case '/' -> sb.append('/');
                    default -> sb.append('\\').append(next);
                }
            } else {
                sb.append(c);
            }
        }
        throw new RuntimeException("Unterminated string");
    }

    private static void skipWhitespace(String json, int[] pos) {
        while (pos[0] < json.length() && Character.isWhitespace(json.charAt(pos[0]))) {
            pos[0]++;
        }
    }

    private static void expect(String json, int[] pos, char expected) {
        if (pos[0] >= json.length() || json.charAt(pos[0]) != expected) {
            throw new RuntimeException("Expected '" + expected + "' at position " + pos[0]);
        }
        pos[0]++;
    }
}
