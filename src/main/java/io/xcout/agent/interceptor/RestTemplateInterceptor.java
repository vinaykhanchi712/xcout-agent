package io.xcout.agent.interceptor;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;

/**
 * Records the target base URL of every outbound RestTemplate call into RuntimeCallRegistry.
 * Added to RestTemplate beans automatically by RestTemplateBeanPostProcessor.
 * Zero overhead beyond a single ConcurrentHashMap.add per unique host.
 */
public class RestTemplateInterceptor implements ClientHttpRequestInterceptor {

    private final RuntimeCallRegistry registry;

    public RestTemplateInterceptor(RuntimeCallRegistry registry) {
        this.registry = registry;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        registry.record(request.getURI().toString());
        return execution.execute(request, body);
    }
}
