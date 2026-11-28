package com.example.bookstore.book.cache;

import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.AfterReturning;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Aspect
@Component
@ConditionalOnProperty(name="coursework.enabled",havingValue="true")
public class CacheInvalidation {
    private final BookDetailCache cache;
    public CacheInvalidation(BookDetailCache cache) {this.cache=cache;}
    // 拦截影响图书详情的写入。若当前有事务同步，等提交后再使缓存失效。
    @AfterReturning("execution(* com.example.bookstore.service.impl.AdminBookServiceImpl.createBook(..)) || execution(* com.example.bookstore.service.impl.AdminBookServiceImpl.update*(..)) || execution(* com.example.bookstore.service.impl.AdminBookServiceImpl.deleteBook(..)) || execution(* com.example.bookstore.service.impl.OrderServiceImpl.checkout(..)) || execution(* com.example.bookstore.service.impl.OrderServiceImpl.directCheckout(..))")
    public void afterWrite() {
        if(TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
                @Override public void afterCommit(){cache.invalidate();}
            });
        else cache.invalidate();
    }
}
