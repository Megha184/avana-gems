package com.avnagems.api.payment;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Startup validation for {@code avna.payment.*}: a blank key id, key secret, or
 * webhook secret must abort context startup with an error naming the missing property.
 */
class RazorpayPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(RazorpayProperties.class)
    static class Config {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Config.class);

    private ApplicationContextRunner withSecrets(String keyId, String keySecret, String webhookSecret) {
        return runner.withPropertyValues(
                "avna.payment.key-id=" + keyId,
                "avna.payment.key-secret=" + keySecret,
                "avna.payment.webhook-secret=" + webhookSecret);
    }

    /** Concatenates the whole cause chain (including bind validation errors) for message assertions. */
    private static String fullMessage(Throwable failure) {
        StringBuilder sb = new StringBuilder();
        for (Throwable t = failure; t != null; t = t.getCause()) {
            sb.append(t).append('\n');
            if (t instanceof BindValidationException bve) {
                bve.getValidationErrors().getAllErrors()
                        .forEach(error -> sb.append(error).append('\n'));
            }
        }
        return sb.toString();
    }

    @Test
    void startupFailsNamingKeyIdWhenBlank() {
        withSecrets("", "secret", "whsecret").run(context -> {
            assertThat(context).hasFailed();
            assertThat(fullMessage(context.getStartupFailure()))
                    .contains("avna.payment.key-id");
        });
    }

    @Test
    void startupFailsNamingKeySecretWhenBlank() {
        withSecrets("rzp_test_x", "", "whsecret").run(context -> {
            assertThat(context).hasFailed();
            assertThat(fullMessage(context.getStartupFailure()))
                    .contains("avna.payment.key-secret");
        });
    }

    @Test
    void startupFailsNamingWebhookSecretWhenBlank() {
        withSecrets("rzp_test_x", "secret", "").run(context -> {
            assertThat(context).hasFailed();
            assertThat(fullMessage(context.getStartupFailure()))
                    .contains("avna.payment.webhook-secret");
        });
    }

    @Test
    void appliesDocumentedDefaultsWhenTimingValuesOmitted() {
        withSecrets("rzp_test_x", "secret", "whsecret").run(context -> {
            RazorpayProperties props = context.getBean(RazorpayProperties.class);
            assertThat(props.getPendingTtlMin()).isEqualTo(30);
            assertThat(props.getExpiryScanMs()).isEqualTo(300_000);
            assertThat(props.getReconcileScanMs()).isEqualTo(120_000);
            assertThat(props.getReconcileMinAgeSec()).isEqualTo(90);
            assertThat(props.getReconcileRefundScanMs()).isEqualTo(300_000);
        });
    }
}
