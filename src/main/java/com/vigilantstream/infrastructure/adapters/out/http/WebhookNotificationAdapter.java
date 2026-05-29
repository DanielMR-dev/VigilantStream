package com.vigilantstream.infrastructure.adapters.out.http;

import com.vigilantstream.domain.model.SecurityAlert;
import com.vigilantstream.domain.ports.out.NotificationPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * HTTP adapter that dispatches critical security alerts to an external webhook endpoint.
 *
 * <p>Converts domain enum fields ({@code LogSeverity}, {@code AlertStatus}) to their
 * String representations via {@code .name()} before constructing the DTO payload.</p>
 */
@Component
public class WebhookNotificationAdapter implements NotificationPort {

    private static final Logger log = LoggerFactory.getLogger(WebhookNotificationAdapter.class);

    private final RestClient restClient;
    private final String webhookUrl;

    public WebhookNotificationAdapter(
            @Value("${app.webhook.critical-alert-url:https://api.corporate-siem.local/v1/incidents}") String webhookUrl,
            @Value("${app.webhook.connection-timeout-ms:2000}") int connectionTimeout,
            @Value("${app.webhook.read-timeout-ms:5000}") int readTimeout) {
        
        this.webhookUrl = webhookUrl;
        
        // Configure standard Java timeouts using client request factory
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectionTimeout);
        requestFactory.setReadTimeout(readTimeout);

        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public void sendCriticalNotification(SecurityAlert alert) {
        log.warn("Preparing to dispatch critical webhook alert for incident: {}", alert.id());
        
        CriticalAlertNotificationDTO payload = new CriticalAlertNotificationDTO(
            alert.id(),
            alert.ruleName(),
            alert.severity().name(),
            alert.targetIp(),
            alert.description(),
            alert.createdAt(),
            alert.status().name(),
            System.getProperty("os.name") + " / " + System.getProperty("user.name")
        );

        try {
            restClient.post()
                    .uri(webhookUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
                    
            log.info("Successfully dispatched critical alert webhook notification to: {}", webhookUrl);
            
        } catch (Exception e) {
            log.error("Failed to deliver critical webhook notification to URL: {}. Alert details: {}", webhookUrl, payload, e);
            // In SIEM systems, we would trigger backup notifications or queue local fallbacks here.
        }
    }
}
