package com.cim.iam.server.token;

import com.cim.iam.server.config.IamProperties;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * IAM RSA 密钥管理（RS256 令牌签发 / JWKS 发布）。
 *
 * <p>优先使用配置注入的 PEM（生产由 KMS 提供）；未配置则在启动时生成临时 RSA-2048 密钥对，
 * 仅用于本地/演示联调（重启失效）。公钥经 {@link JwksController} 以 JWKS 形态发布。</p>
 */
@Slf4j
@Getter
@Component
public class RsaKeyService {

    private final IamProperties properties;
    private PrivateKey privateKey;
    private PublicKey publicKey;
    /** 生效 kid：配置 kid + 公钥材料短指纹。 */
    private String effectiveKid;

    public RsaKeyService(IamProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void init() {
        String privPem = properties.getPrivateKeyPem();
        String pubPem = properties.getPublicKeyPem();
        if (privPem != null && !privPem.isBlank() && pubPem != null && !pubPem.isBlank()) {
            try {
                this.privateKey = parsePrivateKey(privPem);
                this.publicKey = parsePublicKey(pubPem);
                this.effectiveKid = deriveKid();
                log.info("[iam-rsa] 使用配置注入的 RSA 密钥（kid={}）", effectiveKid);
                return;
            } catch (Exception e) {
                log.warn("[iam-rsa] 配置密钥解析失败，回退生成临时密钥对：{}", e.getMessage());
            }
        }
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            KeyPair kp = gen.generateKeyPair();
            this.privateKey = kp.getPrivate();
            this.publicKey = kp.getPublic();
            this.effectiveKid = deriveKid();
            log.warn("[iam-rsa] 已生成临时 RSA-2048 密钥对（kid={}）；生产请由 KMS 注入 PEM",
                    effectiveKid);
        } catch (Exception e) {
            throw new IllegalStateException("RSA 密钥初始化失败", e);
        }
    }

    /** 配置 kid + 公钥 DER 的 SHA-256 前 8 位 hex，密钥换则 kid 变。 */
    private String deriveKid() {
        try {
            byte[] der = publicKey.getEncoded();
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(der);
            StringBuilder sb = new StringBuilder(8);
            for (int i = 0; i < 4; i++) {
                sb.append(String.format("%02x", digest[i]));
            }
            return properties.getKid() + "-" + sb;
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    /**
     * 生效 kid = 配置 kid + 公钥短指纹。
     *
     * <p><b>为什么带指纹</b>：本地模式密钥对为启动时临时生成（重启必换），但配置 kid 恒为
     * {@code iam-rsa-1}——若 kid 不随密钥变，验证端（各业务 ap 的 {@code JwksKeyProvider}）
     * 按 kid 命中旧缓存公钥，签名恒败且不会触发 JWKS 刷新，IAM 一次重启即可让全部接入 ap
     * 锁死到缓存 TTL 耗尽。kid 随密钥变，验证端走「kid 未知 → 拉新 JWKS」路径自动换钥。
     * 生产 PEM 注入时密钥稳定，指纹恒定，kid 不漂移。</p>
     */
    public String getKid() {
        return effectiveKid;
    }

    private static PrivateKey parsePrivateKey(String pem) throws Exception {
        byte[] der = pemToDer(pem, "PRIVATE KEY");
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    private static PublicKey parsePublicKey(String pem) throws Exception {
        byte[] der = pemToDer(pem, "PUBLIC KEY");
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
    }

    private static byte[] pemToDer(String pem, String marker) {
        String body = pem.replaceAll("-----BEGIN " + marker + "-----", "")
                .replaceAll("-----END " + marker + "-----", "")
                .replaceAll("\\s+", "");
        return Base64.getDecoder().decode(body);
    }
}
