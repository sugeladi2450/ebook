package com.example.bookstore.service;

/**
 * 密码传输加密服务接口：负责密码在网络传输过程中的非对称加密。
 * 前端用公钥加密密码后传输，后端用私钥解密后再进行哈希存储。
 */
public interface PasswordCipherService {

    /**
     * 获取 RSA 公钥，供前端加密密码使用。
     * @return Base64 编码的 X.509 格式公钥
     */
    String getPublicKey();

    /**
     * 使用 RSA 私钥解密前端传来的加密文本。
     * @param encryptedText Base64 编码的密文
     * @return 解密后的明文
     */
    String decrypt(String encryptedText);
}
