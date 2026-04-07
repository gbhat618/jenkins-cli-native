package io.jenkins.cli.context;

import io.jenkins.cli.config.ConfigStore;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

/**
 * Handles {@code jenkins-cli context} subcommands for managing server contexts.
 * <p>
 * Argument parsing is hand-rolled rather than using a library like picocli to keep
 * the dependency footprint minimal — fewer dependencies means fewer GraalVM native-image
 * issues (reflection config, build-time init, incomplete classpath workarounds).
 */
public class ContextManager {

    private final ConfigStore store;

    public ContextManager() {
        this.store = new ConfigStore();
    }

    public ContextManager(ConfigStore store) {
        this.store = store;
    }

    public int run(String[] args) {
        if (args.length == 0) {
            return list();
        }
        return switch (args[0]) {
            case "list" -> list();
            case "use" -> use(args);
            case "current" -> current();
            case "add" -> add(args);
            case "delete" -> delete(args);
            case "show" -> show(args);
            case "help", "--help", "-h" -> { printHelp(); yield 0; }
            default -> {
                System.err.println("error: unknown context command: " + args[0]);
                System.err.println("Run 'jenkins-cli context help' for usage.");
                yield 1;
            }
        };
    }

    private int list() {
        if (!store.configExists()) {
            System.out.println("No contexts configured. Use 'jenkins-cli context add' to add one.");
            return 0;
        }
        var config = store.load();
        if (config.getContexts().isEmpty()) {
            System.out.println("No contexts configured. Use 'jenkins-cli context add' to add one.");
            return 0;
        }
        for (var ctx : config.getContexts()) {
            var marker = ctx.name().equals(config.getCurrentContext()) ? "* " : "  ";
            System.out.println(marker + ctx.name());
        }
        return 0;
    }

    private int use(String[] args) {
        if (args.length < 2) {
            System.err.println("usage: jenkins-cli context use <name>");
            return 1;
        }
        var config = loadOrEmpty();
        var name = args[1];
        if (!config.hasContext(name)) {
            System.err.println("error: context '" + name + "' not found");
            return 1;
        }
        config.setCurrentContext(name);
        store.save(config);
        System.out.println("Switched to context \"" + name + "\".");
        return 0;
    }

    private int current() {
        if (!store.configExists()) {
            System.err.println("No current context set. Use 'jenkins-cli context use <name>' to set one.");
            return 1;
        }
        var config = store.load();
        var current = config.getCurrentContext();
        if (current == null || current.isEmpty()) {
            System.err.println("No current context set. Use 'jenkins-cli context use <name>' to set one.");
            return 1;
        }
        System.out.println(current);
        return 0;
    }

    private int add(String[] args) {
        String name = null, url = null, user = null, mode = null;

        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--name" -> name = args[++i];
                case "--url" -> url = args[++i];
                case "--user" -> user = args[++i];
                case "--mode" -> mode = args[++i];
                default -> {
                    System.err.println("error: unknown option: " + args[i]);
                    return 1;
                }
            }
        }

        if (name == null || name.isEmpty()) {
            System.err.println("error: --name is required");
            return 1;
        }
        if (url == null || url.isEmpty()) {
            System.err.println("error: --url is required");
            return 1;
        }
        if (user == null || user.isEmpty()) {
            System.err.println("error: --user is required");
            return 1;
        }

        var token = readToken();
        if (token == null || token.isEmpty()) {
            System.err.println("error: API token is required");
            return 1;
        }

        if (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }

        var config = loadOrEmpty();
        if (config.hasContext(name)) {
            System.err.println("error: context '" + name + "' already exists. Delete it first with 'jenkins-cli context delete " + name + "'.");
            return 1;
        }

        config.addContext(new ServerContext(name, url, user, token, mode));

        if (config.getContexts().size() == 1) {
            config.setCurrentContext(name);
        }

        store.save(config);
        System.out.println("Context \"" + name + "\" added.");
        if (config.getContexts().size() == 1) {
            System.out.println("Set \"" + name + "\" as current context.");
        }
        return 0;
    }

    private String readToken() {
        var console = System.console();
        if (console != null) {
            var chars = console.readPassword("API Token: ");
            return chars != null ? new String(chars) : null;
        }
        System.err.println("warning: reading token from stdin (no terminal detected, input will be visible)");
        System.out.print("API Token: ");
        try {
            var reader = new BufferedReader(new InputStreamReader(System.in));
            return reader.readLine();
        } catch (IOException e) {
            return null;
        }
    }

    private int delete(String[] args) {
        if (args.length < 2) {
            System.err.println("usage: jenkins-cli context delete <name>");
            return 1;
        }
        var config = loadOrEmpty();
        var name = args[1];
        if (!config.hasContext(name)) {
            System.err.println("error: context '" + name + "' not found");
            return 1;
        }
        config.removeContext(name);
        if (name.equals(config.getCurrentContext())) {
            config.setCurrentContext(null);
            System.out.println("Cleared current context (was \"" + name + "\").");
        }
        store.save(config);
        System.out.println("Context \"" + name + "\" deleted.");
        return 0;
    }

    private int show(String[] args) {
        var config = loadOrEmpty();
        var name = args.length >= 2 ? args[1] : config.getCurrentContext();
        if (name == null || name.isEmpty()) {
            System.err.println("error: no current context set and no name provided");
            return 1;
        }
        var ctx = config.getContext(name);
        if (ctx == null) {
            System.err.println("error: context '" + name + "' not found");
            return 1;
        }
        System.out.println("Context: " + ctx.name());
        System.out.println("URL:     " + ctx.url());
        System.out.println("User:    " + ctx.user());
        System.out.println("Token:   " + ctx.maskedToken());
        if (ctx.mode() != null) {
            System.out.println("Mode:    " + ctx.mode());
        }
        return 0;
    }

    private ContextConfig loadOrEmpty() {
        return store.configExists() ? store.load() : new ContextConfig();
    }

    private void printHelp() {
        System.out.println("jenkins-cli context - Manage Jenkins server contexts\n");
        System.out.println("Usage:");
        System.out.println("  jenkins-cli context                  List all contexts (* marks current)");
        System.out.println("  jenkins-cli context use <name>       Switch to a context");
        System.out.println("  jenkins-cli context current          Print the current context name");
        System.out.println("  jenkins-cli context add [options]    Add a new context");
        System.out.println("  jenkins-cli context delete <name>    Delete a context");
        System.out.println("  jenkins-cli context show [name]      Show context details (default: current)");
        System.out.println("  jenkins-cli context help             Show this help\n");
        System.out.println("Add options:");
        System.out.println("  --name <name>     Context name");
        System.out.println("  --url <url>       Jenkins server URL");
        System.out.println("  --user <username> Jenkins username");
        System.out.println("  --mode <mode>     Connection mode: http, ssh, or websocket\n");
        System.out.println("The API token is always prompted interactively (never passed as a flag).\n");
        System.out.println("Configuration: " + new ConfigStore().getConfigPath());
    }
}
