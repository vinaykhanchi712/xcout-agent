package io.xcout.agent.interceptor;

import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared store for outbound HTTP base-URLs observed at runtime.
 * Written by RestTemplateInterceptor / WebClientBeanPostProcessor on every outbound call;
 * read by MetadataPublisher on each scheduled republish.
 *
 * Only the normalized base URL (scheme + host + port) is stored — individual paths
 * and query parameters are discarded to keep the set small and stable.
 */
public class RuntimeCallRegistry {

    private final Set<String> observedUrls = ConcurrentHashMap.newKeySet();

    public void record(String rawUrl) {
        String normalized = normalize(rawUrl);
        if (normalized != null) observedUrls.add(normalized);
    }

    public List<String> getAll() {
        return List.copyOf(observedUrls);
    }

    private String normalize(String raw) {
        try {
            URI uri = new URI(raw);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return null;
            int port = uri.getPort();
            return scheme + "://" + host + (port != -1 ? ":" + port : "");
        } catch (Exception e) {
            return null;
        }
    }
}
