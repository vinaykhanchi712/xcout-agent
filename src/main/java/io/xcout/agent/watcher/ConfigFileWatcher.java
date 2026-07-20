package io.xcout.agent.watcher;

import io.xcout.agent.publisher.MetadataPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;

import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY;

/**
 * Watches the working directory (and ./config/) for changes to .properties, .yml, and .yaml files.
 * On change, triggers a re-scan and re-publish so the dashboard reflects updated config values
 * without needing a service restart.
 *
 * Only meaningful in local dev — in containers the config is baked into the image.
 */
public class ConfigFileWatcher implements ApplicationListener<ApplicationReadyEvent>, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(ConfigFileWatcher.class);

    private final MetadataPublisher publisher;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(
            r -> new Thread(r, "xcout-config-watcher"));

    private WatchService watchService;

    public ConfigFileWatcher(MetadataPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        try {
            watchService = FileSystems.getDefault().newWatchService();
            register(Paths.get(System.getProperty("user.dir")));
            register(Paths.get(System.getProperty("user.dir"), "config"));
            executor.execute(this::watchLoop);
            log.info("[xcout-agent] Watching config files for changes");
        } catch (IOException e) {
            log.debug("[xcout-agent] ConfigFileWatcher could not start: {}", e.getMessage());
        }
    }

    private void register(Path dir) {
        try {
            if (Files.isDirectory(dir)) {
                dir.register(watchService, ENTRY_MODIFY);
            }
        } catch (IOException ignored) {}
    }

    private void watchLoop() {
        while (!Thread.currentThread().isInterrupted()) {
            WatchKey key;
            try {
                key = watchService.take();
            } catch (InterruptedException | ClosedWatchServiceException e) {
                Thread.currentThread().interrupt();
                return;
            }

            boolean configChanged = key.pollEvents().stream()
                    .map(e -> e.context().toString())
                    .anyMatch(f -> f.endsWith(".properties") || f.endsWith(".yml") || f.endsWith(".yaml"));

            if (configChanged) {
                log.info("[xcout-agent] Config change detected — republishing metadata");
                // Small delay so the file write completes before we re-read
                try { Thread.sleep(500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                publisher.publishNow();
            }

            key.reset();
        }
    }

    @Override
    public void destroy() {
        executor.shutdownNow();
        if (watchService != null) {
            try { watchService.close(); } catch (IOException ignored) {}
        }
    }
}
