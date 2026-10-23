package com.example.bookstore.exception;

/**
 * 余额不足异常（修复 BUG-008：结算按余额支付，余额不足时拒绝下单）。
 */
public class InsufficientBalanceException extends RuntimeException {
    public InsufficientBalanceException(String message) {
        super(message);
    }
}
