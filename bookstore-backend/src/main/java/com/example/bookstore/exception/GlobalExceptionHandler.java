package com.example.bookstore.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import jakarta.validation.ConstraintViolationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 全局异常处理器：统一所有错误响应格式为 {success:false, error:"错误码", message:"错误信息"}
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<Map<String,Object>> handleStatus(org.springframework.web.server.ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(Map.of(
            "success",false,"error",exception.getStatusCode().toString(),
            "message",exception.getReason()==null?"Request failed":exception.getReason()));
    }


    /**
     * 路径不存在（404）
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNoResourceFound(NoResourceFoundException exception) {
        return buildErrorResponse(HttpStatus.NOT_FOUND, "NOT_FOUND", "请求路径不存在", null);
    }

    /**
     * 请求方法不支持（405，比如对GET接口发POST）
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMethodNotSupported(HttpRequestMethodNotSupportedException exception) {
        return buildErrorResponse(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "请求方法不支持", null);
    }

    /**
     * 参数校验错误（@Valid 请求体校验失败）
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            fields.put(error.getField(), error.getDefaultMessage());
        }
        return buildErrorResponse(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "参数校验失败", fields);
    }

    /**
     * 路径参数类型不匹配（400，比如 GET /api/books/abc 里 abc 转不成 Long）
     * 不单独处理的话会掉进兜底 Exception，变成 500。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        String message = "参数 " + exception.getName() + " 类型不正确: " + exception.getValue();
        return buildErrorResponse(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message, null);
    }

    /**
     * 缺少必需的请求参数（400）
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Object>> handleMissingParam(MissingServletRequestParameterException exception) {
        String message = "缺少必需的请求参数: " + exception.getParameterName();
        return buildErrorResponse(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message, null);
    }

    /**
     * 参数约束校验错误（@RequestParam/@PathVariable校验失败）
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraintViolation(ConstraintViolationException exception) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, "BAD_REQUEST", exception.getMessage(), null);
    }

    @ExceptionHandler(DuplicateUsernameException.class)
    public ResponseEntity<Map<String, Object>> handleDuplicateUsername(DuplicateUsernameException exception) {
        return buildErrorResponse(HttpStatus.CONFLICT, "CONFLICT", exception.getMessage(), null);
    }

    @ExceptionHandler(DuplicateContactException.class)
    public ResponseEntity<Map<String, Object>> handleDuplicateContact(DuplicateContactException exception) {
        return buildErrorResponse(HttpStatus.CONFLICT, "CONFLICT", exception.getMessage(), null);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidCredentials(InvalidCredentialsException exception) {
        return buildErrorResponse(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", exception.getMessage(), null);
    }

    @ExceptionHandler(AccountDisabledException.class)
    public ResponseEntity<Map<String, Object>> handleAccountDisabled(AccountDisabledException exception) {
        return buildErrorResponse(HttpStatus.FORBIDDEN, "FORBIDDEN", exception.getMessage(), null);
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    public ResponseEntity<Map<String, Object>> handleForbiddenOperation(ForbiddenOperationException exception) {
        return buildErrorResponse(HttpStatus.FORBIDDEN, "FORBIDDEN", exception.getMessage(), null);
    }

    @ExceptionHandler(EmptyCartException.class)
    public ResponseEntity<Map<String, Object>> handleEmptyCart(EmptyCartException exception) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, "BAD_REQUEST", exception.getMessage(), null);
    }

    @ExceptionHandler(PasswordChangeException.class)
    public ResponseEntity<Map<String, Object>> handlePasswordChange(PasswordChangeException exception) {
        return buildErrorResponse(HttpStatus.BAD_REQUEST, "BAD_REQUEST", exception.getMessage(), null);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleResourceNotFound(ResourceNotFoundException exception) {
        return buildErrorResponse(HttpStatus.NOT_FOUND, "NOT_FOUND", exception.getMessage(), null);
    }

    @ExceptionHandler(AssistantConfigurationException.class)
    public ResponseEntity<Map<String, Object>> handleAssistantConfiguration(AssistantConfigurationException exception) {
        return buildErrorResponse(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", exception.getMessage(), null);
    }

    @ExceptionHandler(DeepSeekApiException.class)
    public ResponseEntity<Map<String, Object>> handleDeepSeekApi(DeepSeekApiException exception) {
        return buildErrorResponse(HttpStatus.BAD_GATEWAY, "BAD_GATEWAY", exception.getMessage(), null);
    }

    /**
     * 兜底异常处理器：接住所有未被前面处理的异常，统一返回格式
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleAllException(Exception exception) {
        return buildErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "服务器内部错误", null);
    }

    /**
     * 构造统一错误响应体
     */
    private ResponseEntity<Map<String, Object>> buildErrorResponse(HttpStatus status, String errorCode, String message, Object details) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("error", errorCode);
        body.put("message", message);
        if (details != null) {
            body.put("details", details);
        }
        return ResponseEntity.status(status).body(body);
    }
}
