package io.jenkins.cli;

import hudson.cli.CLI;
import io.jenkins.cli.config.ConfigStore;
import io.jenkins.cli.context.ContextManager;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * Entry point that adds multi-server context management on top of the official Jenkins CLI.
 * <p>
 * Routes {@code context} subcommands to {@link ContextManager}, and for all other commands
 * loads the active context's credentials and delegates to {@link CLI#_main(String[])}.
 */
public class Main {

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && "context".equals(args[0])) {
            var subArgs = Arrays.copyOfRange(args, 1, args.length);
            System.exit(new ContextManager().run(subArgs));
            return;
        }

        var argList = new ArrayList<>(Arrays.asList(args));
        injectContextCredentials(argList);
        var exitCode = CLI._main(argList.toArray(new String[0]));
        System.exit(exitCode);
    }

    /**
     * Prepends {@code -s URL -auth user:token} to the in-memory args list from the active context.
     * <p>
     * This is secure: credentials are injected into a Java method parameter, not the OS process
     * command line. They never appear in {@code ps} output or {@code /proc/PID/cmdline}.
     * Skipped entirely if the user already provided explicit {@code -s}, {@code -auth}, or {@code -bearer}.
     */
    private static void injectContextCredentials(ArrayList<String> args) {
        if (args.contains("-s") || args.contains("-auth") || args.contains("-bearer")) {
            return;
        }

        var contextName = extractContextOverride(args);
        var store = new ConfigStore();
        if (!store.configExists()) {
            return;
        }

        var config = store.load();
        var context = switch (contextName) {
            case String name -> {
                var found = config.getContext(name);
                if (found == null) {
                    System.err.println("error: context '" + name + "' not found");
                    System.exit(1);
                }
                yield found;
            }
            case null -> {
                var current = config.getCurrentContext();
                if (current == null || current.isEmpty()) yield null;
                yield config.getContext(current);
            }
        };

        if (context == null) return;

        args.add(0, "-auth");
        args.add(1, context.user() + ":" + context.token());
        args.add(0, "-s");
        args.add(1, context.url());

        // WebSocket (Jenkins CLI default) doesn't work in native-image due to Tyrus reflection
        // issues. Default to HTTP which is functionally identical and reliable.
        if (!args.contains("-http") && !args.contains("-ssh") && !args.contains("-webSocket")) {
            var mode = context.mode() != null ? context.mode() : "http";
            switch (mode) {
                case "ssh" -> args.add(0, "-ssh");
                case "websocket" -> args.add(0, "-webSocket");
                default -> args.add(0, "-http");
            }
        }
    }

    private static String extractContextOverride(ArrayList<String> args) {
        var idx = args.indexOf("--context");
        if (idx < 0 || idx + 1 >= args.size()) {
            return null;
        }
        var name = args.get(idx + 1);
        args.remove(idx + 1);
        args.remove(idx);
        return name;
    }
}
