package com.avnagems.api.payment;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

/**
 * HMAC-SHA256 verification of Razorpay payment and webhook signatures (LLD-2).
 *
 * <p>Both checks compute a lowercase-hex HMAC-SHA256 of the payload and compare
 * it against the supplied signature using the constant-time
 * {@link MessageDigest#isEqual(byte[], byte[])} — never {@code String.equals}.
 *
 * <p>Pure component: no state is read or written. Null or malformed inputs
 * return {@code false}; the methods never throw.
 */
@Service
public class SignatureVerifier {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private final RazorpayProperties props;

    public SignatureVerifier(RazorpayProperties props) {
        this.props = props;
    }

    /**
     * Verifies the browser-callback payment signature:
     * {@code HMAC-SHA256(razorpayOrderId + "|" + razorpayPaymentId, keySecret)}.
     *
     * @return {@code true} iff the HMAC matches byte-for-byte; {@code false}
     *         for null/malformed inputs, never an exception
     */
    public boolean verifyPaymentSignature(String razorpayOrderId, String razorpayPaymentId, String signature) {
        if (razorpayOrderId == null || razorpayPaymentId == null || signature == null) {
            return false;
        }
        return matches(razorpayOrderId + "|" + razorpayPaymentId, props.getKeySecret(), signature);
    }

    /**
     * Verifies the webhook signature: {@code HMAC-SHA256(rawBody, webhookSecret)}
     * over the exact raw request body as received (no re-serialization).
     *
     * @return {@code true} iff the HMAC matches byte-for-byte; {@code false}
     *         for null/malformed inputs, never an exception
     */
    public boolean verifyWebhookSignature(String rawBody, String headerSignature) {
        if (rawBody == null || headerSignature == null) {
            return false;
        }
        return matches(rawBody, props.getWebhookSecret(), headerSignature);
    }

    private static boolean matches(String payload, String secret, String signature) {
        if (secret == null || secret.isEmpty()) {
            return false;
        }
        try {
            byte[] expected = hmacSha256Hex(payload, secret);
            return MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            // Defensive: HmacSHA256 is a mandatory JCA algorithm, but the
            // contract is "never throw" — treat any crypto failure as a mismatch.
            return false;
        }
    }

    private static byte[] hmacSha256Hex(String payload, String secret) throws GeneralSecurityException {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
        byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        byte[] hex = new byte[raw.length * 2];
        for (int i = 0; i < raw.length; i++) {
            int b = raw[i] & 0xFF;
            hex[i * 2] = (byte) HEX[b >>> 4];
            hex[i * 2 + 1] = (byte) HEX[b & 0x0F];
        }
        return hex;
    }
}
