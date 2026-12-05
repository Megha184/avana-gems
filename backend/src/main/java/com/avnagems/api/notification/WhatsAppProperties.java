package com.avnagems.api.notification;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Meta WhatsApp Business Cloud API configuration.
 * When phoneId or token is blank, WhatsApp notifications are safely skipped.
 */
@Component
@ConfigurationProperties(prefix = "avna.whatsapp")
public class WhatsAppProperties {

    private String phoneId = "";
    private String token = "";
    private String templateName = "order_confirmation";
    private String templateLang = "en";
    private String baseUrl = "https://avanagems.com";

    public String getPhoneId() { return phoneId; }
    public void setPhoneId(String phoneId) { this.phoneId = phoneId; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public String getTemplateName() { return templateName; }
    public void setTemplateName(String templateName) { this.templateName = templateName; }

    public String getTemplateLang() { return templateLang; }
    public void setTemplateLang(String templateLang) { this.templateLang = templateLang; }

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

    public boolean isConfigured() {
        return phoneId != null && !phoneId.isBlank() && token != null && !token.isBlank();
    }
}
