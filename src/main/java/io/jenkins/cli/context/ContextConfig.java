package io.jenkins.cli.context;

import java.util.ArrayList;
import java.util.List;

public class ContextConfig {

    private String currentContext;
    private final List<ServerContext> contexts = new ArrayList<>();

    public String getCurrentContext() { return currentContext; }
    public void setCurrentContext(String currentContext) { this.currentContext = currentContext; }

    public List<ServerContext> getContexts() { return contexts; }

    public void setContexts(List<ServerContext> contexts) {
        this.contexts.clear();
        this.contexts.addAll(contexts);
    }

    public ServerContext getContext(String name) {
        return contexts.stream()
                .filter(c -> name.equals(c.name()))
                .findFirst()
                .orElse(null);
    }

    public boolean hasContext(String name) {
        return getContext(name) != null;
    }

    public void addContext(ServerContext context) {
        contexts.add(context);
    }

    public void removeContext(String name) {
        contexts.removeIf(c -> name.equals(c.name()));
    }
}
