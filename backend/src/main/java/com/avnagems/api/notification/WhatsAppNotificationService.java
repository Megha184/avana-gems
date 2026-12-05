package com.avnagems.api.notification;

import com.avnagems.api.order.Order;
import com.avnagems.api.order.OrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Sends structured order confirmation & invoice links via Meta WhatsApp Business Cloud API.
 * Failures are logged and never block or roll back order placement/payment capture.
 */
@Service
public class WhatsAppNotificationService {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppNotificationService.class);
    private static final String GRAPH_URL_TEMPLATE = "https://graph.facebook.com/v21.0/%s/messages";

    private final WhatsAppProperties props;
    private final OrderRepository orderRepository;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public WhatsAppNotificationService(
            WhatsAppProperties props,
            OrderRepository orderRepository,
            ObjectMapper objectMapper) {
        this.props = props;
        this.orderRepository = orderRepository;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /** Loads the order by id and sends a WhatsApp confirmation asynchronously. */
    public void sendOrderConfirmation(Long orderId) {
        if (!props.isConfigured() || orderId == null) {
            return;
        }
        orderRepository.findById(orderId).ifPresent(this::sendOrderConfirmation);
    }

    /** Sends a WhatsApp order confirmation asynchronously for a confirmed order. */
    public void sendOrderConfirmation(Order order) {
        if (!props.isConfigured() || order == null) {
            return;
        }
        String toPhone = normalizeIndianPhone(order.getShipPhone());
        if (toPhone == null) {
            log.warn("Skipping WhatsApp notification for order {}: invalid phone", order.getId());
            return;
        }

        String customerName = order.getShipName() != null && !order.getShipName().isBlank()
                ? order.getShipName()
                : "Customer";
        String orderNumber = "#" + order.getId();
        String total = "₹" + order.getTotal().toPlainString();
        String invoiceUrl = props.getBaseUrl().replaceAll("/+$", "") + "/orders/" + order.getId();

        CompletableFuture.runAsync(() -> postTemplateMessage(order.getId(), toPhone, customerName, orderNumber, total, invoiceUrl));
    }

    private void postTemplateMessage(
            Long orderId,
            String toPhone,
            String customerName,
            String orderNumber,
            String total,
            String invoiceUrl) {
        try {
            Map<String, Object> template = new LinkedHashMap<>();
            template.put("name", props.getTemplateName());
            template.put("language", Map.of("code", props.getTemplateLang()));

            // Meta's default 'hello_world' sandbox template takes no body parameters.
            if (!"hello_world".equalsIgnoreCase(props.getTemplateName())) {
                template.put("components", List.of(Map.of(
                        "type", "body",
                        "parameters", List.of(
                                Map.of("type", "text", "text", customerName),
                                Map.of("type", "text", "text", orderNumber),
                                Map.of("type", "text", "text", total),
                                Map.of("type", "text", "text", invoiceUrl)
                        )
                )));
            }

            Map<String, Object> body = Map.of(
                    "messaging_product", "whatsapp",
                    "to", toPhone,
                    "type", "template",
                    "template", template
            );

            String json = objectMapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(String.format(GRAPH_URL_TEMPLATE, props.getPhoneId().trim())))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + props.getToken().trim())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("WhatsApp confirmation sent for order {} to {}", orderId, toPhone);
            } else {
                log.warn("WhatsApp API error for order {} (status {}): {}", orderId, response.statusCode(), response.body());
            }
        } catch (Exception e) {
            log.warn("Failed to send WhatsApp confirmation for order {}: {}", orderId, e.getMessage());
        }
    }

    static String normalizeIndianPhone(String raw) {
        if (raw == null) return null;
        String digits = raw.replaceAll("\\D", "").replaceFirst("^0+", "");
        if (digits.length() == 10) {
            return "91" + digits;
        }
        return digits.length() >= 11 ? digits : null;
    }
}
