package com.avnagems.api.payment;

import com.avnagems.api.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.assertThat;

class RazorpayPropertiesIT extends AbstractIntegrationTest {

    @Autowired RazorpayProperties payment;

    @Test
    void bindsSecretsFromConfiguration() {
        assertThat(payment.getKeyId()).isEqualTo("rzp_test_dummykeyid");
        assertThat(payment.getKeySecret()).isEqualTo("test-key-secret");
        assertThat(payment.getWebhookSecret()).isEqualTo("test-webhook-secret");
    }

    @Test
    void bindsTimingDefaultsFromApplicationYml() {
        assertThat(payment.getPendingTtlMin()).isEqualTo(30);
        assertThat(payment.getExpiryScanMs()).isEqualTo(300_000);
        assertThat(payment.getReconcileScanMs()).isEqualTo(120_000);
        assertThat(payment.getReconcileMinAgeSec()).isEqualTo(90);
        assertThat(payment.getReconcileRefundScanMs()).isEqualTo(300_000);
    }
}
