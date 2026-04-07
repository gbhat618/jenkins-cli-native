package io.jenkins.cli.config;

import io.jenkins.cli.context.ContextConfig;
import io.jenkins.cli.context.ServerContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ConfigStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void roundTripSaveAndLoad() {
        var store = new ConfigStore(tempDir.resolve("config.json"));

        var config = new ContextConfig();
        config.setCurrentContext("prod");
        config.addContext(new ServerContext("prod", "https://jenkins.prod.example.com", "admin", "secret123", "http"));
        config.addContext(new ServerContext("staging", "https://jenkins.staging.example.com", "deploy", "token456", null));

        store.save(config);
        assertTrue(store.configExists());

        var loaded = store.load();
        assertEquals("prod", loaded.getCurrentContext());
        assertEquals(2, loaded.getContexts().size());

        var prod = loaded.getContext("prod");
        assertNotNull(prod);
        assertEquals("https://jenkins.prod.example.com", prod.url());
        assertEquals("admin", prod.user());
        assertEquals("secret123", prod.token());
        assertEquals("http", prod.mode());

        var staging = loaded.getContext("staging");
        assertNotNull(staging);
        assertNull(staging.mode());
    }

    @Test
    void configNotExistsBeforeCreation() {
        var store = new ConfigStore(tempDir.resolve("nonexistent.json"));
        assertFalse(store.configExists());
    }

    @Test
    void emptyConfig() {
        var config = new ContextConfig();
        var json = ConfigStore.serialize(config);
        var parsed = ConfigStore.parse(json);

        assertNull(parsed.getCurrentContext());
        assertTrue(parsed.getContexts().isEmpty());
    }

    @Test
    void specialCharactersInToken() {
        var config = new ContextConfig();
        config.addContext(new ServerContext("test", "http://localhost", "user", "tok\"en\\with\nnewline", null));

        var json = ConfigStore.serialize(config);
        var parsed = ConfigStore.parse(json);

        assertEquals("tok\"en\\with\nnewline", parsed.getContext("test").token());
    }

    @Test
    void addAndRemoveContext() {
        var store = new ConfigStore(tempDir.resolve("config.json"));

        var config = new ContextConfig();
        config.addContext(new ServerContext("a", "http://a", "u", "t", null));
        config.addContext(new ServerContext("b", "http://b", "u", "t", null));
        config.setCurrentContext("a");
        store.save(config);

        var loaded = store.load();
        assertEquals(2, loaded.getContexts().size());
        assertTrue(loaded.hasContext("a"));
        assertTrue(loaded.hasContext("b"));
        assertFalse(loaded.hasContext("c"));

        loaded.removeContext("a");
        store.save(loaded);

        var reloaded = store.load();
        assertEquals(1, reloaded.getContexts().size());
        assertFalse(reloaded.hasContext("a"));
    }
}
