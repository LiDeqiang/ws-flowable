package com.company.wsflowable.config.security;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * HMAC-SHA256 签名工具。
 *
 * <p>待签名规范串：{@code 时间戳 + "\n" + HTTP方法 + "\n" + 请求路径 + "\n" +
 * 请求体SHA-256(十六进制)}；GET 等无 body 请求以空字节数组的摘要入串。
 * 平台与接入方必须使用同一规范，禁止单方面调整。</p>
 */
@Component
public class HmacSignatureVerifier {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    /**
     * 计算规范串的 HMAC-SHA256 十六进制摘要。
     *
     * @param secret      接入方明文密钥
     * @param timestamp   请求时间戳
     * @param method      HTTP 方法
     * @param requestUri  请求路径（不含主机名）
     * @param body        原始请求体字节
     * @return 小写十六进制签名
     */
    public String sign(String secret, String timestamp, String method, String requestUri, byte[] body) {
        String canonical = timestamp + "\n" + method + "\n" + requestUri + "\n" + sha256Hex(body);
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] raw = mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
            return toHex(raw);
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC 签名计算失败", ex);
        }
    }

    /**
     * 常量时间比较签名，避免计时侧信道。
     *
     * @param expected 期望签名
     * @param actual   实际签名
     * @return 是否一致
     */
    public boolean matches(String expected, String actual) {
        if (expected == null || actual == null || expected.length() != actual.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < expected.length(); i++) {
            diff |= expected.charAt(i) ^ actual.charAt(i);
        }
        return diff == 0;
    }

    private String sha256Hex(byte[] body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return toHex(digest.digest(body == null ? new byte[0] : body));
        } catch (Exception ex) {
            throw new IllegalStateException("请求体摘要计算失败", ex);
        }
    }

    /** JDK 8 兼容的小写十六进制编码。 */
    private String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}
