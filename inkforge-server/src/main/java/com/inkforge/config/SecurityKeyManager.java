package com.inkforge.config;

import com.inkforge.config.InkForgeProperties.Security;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * API Key 加密链路（任务 M0-5，NFR-7）：
 * <ul>
 *   <li>AES-256 主密钥存放于本地文件（默认 ~/.inkforge/secret.key），首次启动自动生成，
 *       不入库、不进代码库——即使数据库泄露，Key 仍是密文；</li>
 *   <li>加密采用 AES-256-GCM，随机 12 字节 IV，密文格式 = IV(12B) + 密文(含 128bit 认证标签)，自包含；</li>
 *   <li>全链路不输出密钥明文与主密钥内容（日志零打印）。</li>
 * </ul>
 */
@Slf4j
@Component
public class SecurityKeyManager {

    private static final int KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final String CIPHER_TRANSFORMATION = "AES/GCM/NoPadding";

    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec masterKey;

    public SecurityKeyManager(InkForgeProperties properties) {
        Path keyPath = expandPath(properties.getSecurity().getKeyFile());
        this.masterKey = loadOrCreate(keyPath);
    }

    /**
     * AES-256-GCM 加密：输出 = 12 字节随机 IV + 密文（自包含认证标签）。
     */
    public byte[] encrypt(byte[] plaintext) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext);
            byte[] result = new byte[IV_BYTES + encrypted.length];
            System.arraycopy(iv, 0, result, 0, IV_BYTES);
            System.arraycopy(encrypted, 0, result, IV_BYTES, encrypted.length);
            return result;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("API Key 加密失败（AES-256-GCM）", e);
        }
    }

    /**
     * AES-256-GCM 解密：输入格式见 {@link #encrypt(byte[])}。
     */
    public byte[] decrypt(byte[] ciphertextWithIv) {
        if (ciphertextWithIv == null || ciphertextWithIv.length <= IV_BYTES) {
            throw new IllegalArgumentException("密文格式非法：长度不足（缺少 IV 前缀）");
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            System.arraycopy(ciphertextWithIv, 0, iv, 0, IV_BYTES);
            Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return cipher.doFinal(ciphertextWithIv, IV_BYTES, ciphertextWithIv.length - IV_BYTES);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("API Key 解密失败（密文损坏或主密钥不匹配）", e);
        }
    }

    /** 字符串便捷封装（M0-7 Provider 配置读写使用） */
    public byte[] encryptString(String plaintext) {
        return encrypt(plaintext.getBytes(StandardCharsets.UTF_8));
    }

    public String decryptToString(byte[] ciphertextWithIv) {
        return new String(decrypt(ciphertextWithIv), StandardCharsets.UTF_8);
    }

    private SecretKeySpec loadOrCreate(Path keyPath) {
        try {
            if (Files.exists(keyPath)) {
                byte[] keyBytes = Base64.getDecoder().decode(Files.readString(keyPath).trim());
                if (keyBytes.length != KEY_BYTES) {
                    throw new IllegalStateException("主密钥文件长度非法（期望 32 字节）："
                            + keyPath + "（删除该文件后重启将自动重新生成，已加密数据将无法解密）");
                }
                log.info("已加载 AES-256 主密钥：{}", keyPath);
                return new SecretKeySpec(keyBytes, "AES");
            }
            byte[] keyBytes = new byte[KEY_BYTES];
            random.nextBytes(keyBytes);
            Files.createDirectories(keyPath.getParent());
            Files.writeString(keyPath, Base64.getEncoder().encodeToString(keyBytes));
            restrictPermission(keyPath);
            log.info("首次启动：已生成 AES-256 主密钥文件 {}", keyPath);
            return new SecretKeySpec(keyBytes, "AES");
        } catch (IOException e) {
            throw new IllegalStateException("主密钥文件读写失败：" + keyPath, e);
        }
    }

    /** POSIX 权限收紧（仅属主可读写）；Windows 无 POSIX 细粒度 ACL，保持默认（本地单机环境） */
    private void restrictPermission(Path keyPath) {
        try {
            Files.setPosixFilePermissions(keyPath, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException ignored) {
            // Windows 平台忽略；单机环境下家目录文件默认仅当前用户可见
        }
    }

    /** 展开 key-file 路径中的 ~ 为用户主目录 */
    static Path expandPath(String raw) {
        String trimmed = raw.trim();
        if (trimmed.startsWith("~")) {
            String home = System.getProperty("user.home");
            trimmed = trimmed.length() == 1
                    ? home
                    : home + trimmed.substring(1);
        }
        return Path.of(trimmed);
    }
}