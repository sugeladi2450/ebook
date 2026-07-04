package com.example.bookstore.service;

/**
 * 密码编码服务接口：定义密码的加密和验证策略。
 * 通过接口与实现分离，可以灵活替换不同的加密算法（PBKDF2、BCrypt、Argon2 等）。
 */
public interface PasswordService {

    /**
     * 对原始密码进行加密编码。
     * @param rawPassword 明文密码
     * @return 编码后的密文（含算法标识、盐值和哈希值）
     */
    String encode(String rawPassword);

    /**
     * 验证原始密码是否与已存储的密文匹配。
     * @param rawPassword 用户输入的明文密码
     * @param storedPassword 数据库中存储的密文
     * @return true 表示密码匹配
     */
    boolean matches(String rawPassword, String storedPassword);
}
