package com.inkforge.config;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.inkforge.config.InkForgeProperties.Security;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 任务 M0-5 验收测试：主密钥生成/加载、随机 IV、加解密往返。
 */
class SecurityKeyManagerTest {

    @TempDir
    Path tempDir;

    private InkForgeProperties propsWithKeyFile(String keyFile) {
        InkForgeProperties props = new InkForgeProperties();
        Security security = new Security();
        security.setKeyFile(keyFile);
        props.setSecurity(security);
        return props;
    }

    /** 验收：~ 路径展开（设计默认 key-file 位于用户主目录） */
    @Test
    void expandTildePath() {
        String home = System.getProperty("user.home");
        assertEquals(Path.of(home), SecurityKeyManager.expandPath("~"));
        assertEquals(Path.of(home, ".inkforge", "secret.key"),
                SecurityKeyManager.expandPath("~/.inkforge/secret.key"));
    }

    /** 验收：密钥文件缺失时首次启动自动生成（32 字节 Base64） */
    @Test
    void autoGenerateKeyFileWhenMissing() throws Exception {
        Path keyFile = tempDir.resolve("sub").resolve("secret.key");
        assertFalse(Files.exists(keyFile));

        new SecurityKeyManager(propsWithKeyFile(keyFile.toString()));

        assertTrue(Files.exists(keyFile), "首次启动应自动生成密钥文件");
        byte[] decoded = Base64.getDecoder().decode(Files.readString(keyFile).trim());
        assertEquals(32, decoded.length, "主密钥应为 256 位（32 字节）");
    }

    /** 验收：已存在密钥文件则加载（两个实例共享同一密钥 → 跨实例可解密） */
    @Test
    void reuseExistingKeyFile() {
        Path keyFile = tempDir.resolve("secret.key");
        SecurityKeyManager first = new SecurityKeyManager(propsWithKeyFile(keyFile.toString()));
        byte[] ciphertext = first.encryptString("sk-cross-instance-secret");

        SecurityKeyManager second = new SecurityKeyManager(propsWithKeyFile(keyFile.toString()));
        assertEquals("sk-cross-instance-secret", second.decryptToString(ciphertext),
                "第二实例必须加载同一主密钥才能解密");
    }

    /** 验收：同一明文加密两次产生不同密文（随机 IV 生效），且均可正确解密 */
    @Test
    void randomIvProducesDifferentCiphertext() {
        SecurityKeyManager manager =
                new SecurityKeyManager(propsWithKeyFile(tempDir.resolve("secret.key").toString()));
        String plaintext = "sk-abcdef1234567890";

        byte[] cipher1 = manager.encryptString(plaintext);
        byte[] cipher2 = manager.encryptString(plaintext);

        assertNotEquals(Base64.getEncoder().encodeToString(cipher1),
                Base64.getEncoder().encodeToString(cipher2),
                "随机 IV 生效时两次密文必然不同");
        assertArrayEquals(plaintext.getBytes(), manager.decrypt(cipher1));
        assertArrayEquals(plaintext.getBytes(), manager.decrypt(cipher2));
    }

    /** 验收：中文与特殊字符加解密往返一致 */
    @Test
    void roundTripWithChineseAndSpecialChars() {
        SecurityKeyManager manager =
                new SecurityKeyManager(propsWithKeyFile(tempDir.resolve("secret.key").toString()));
        String plaintext = "API-Key: N@deshiko0304 ✓ 中文内容测试～";

        assertEquals(plaintext, manager.decryptToString(manager.encryptString(plaintext)));
    }
}