package com.example.bookstore.service;

import com.example.bookstore.dto.request.LoginRequest;
import com.example.bookstore.dto.request.RegisterUserRequest;
import com.example.bookstore.dto.response.UserResponse;
import com.example.bookstore.entity.User;
import com.example.bookstore.exception.AccountDisabledException;
import com.example.bookstore.exception.DuplicateUsernameException;
import com.example.bookstore.exception.InvalidCredentialsException;
import com.example.bookstore.exception.PasswordChangeException;
import com.example.bookstore.repository.UserRepository;
import com.example.bookstore.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * UserServiceImpl 单元测试：覆盖注册、登录、禁用账号、密码验证等核心用户场景。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("用户服务单元测试")
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordService passwordService;
    @Mock
    private PasswordCipherService passwordCipherService;

    @InjectMocks
    private UserServiceImpl userService;

    private User activeUser;
    private User disabledUser;

    @BeforeEach
    void setUp() {
        activeUser = new User();
        activeUser.setId(1L);
        activeUser.setUsername("testuser");
        activeUser.setPassword("encoded_password");
        activeUser.setEmail("test@example.com");
        activeUser.setRole("CUSTOMER");
        activeUser.setStatus("ACTIVE");

        disabledUser = new User();
        disabledUser.setId(2L);
        disabledUser.setUsername("disableduser");
        disabledUser.setPassword("encoded_password_2");
        disabledUser.setEmail("disabled@example.com");
        disabledUser.setRole("CUSTOMER");
        disabledUser.setStatus("DISABLED");
    }

    @Nested
    @DisplayName("用户注册")
    class Register {

        @Test
        @DisplayName("正常注册新用户")
        void shouldRegisterNewUser() {
            RegisterUserRequest request = new RegisterUserRequest(
                    "newuser", "pass123", "pass123", "new@test.com", "新用户", null);
            given(userRepository.existsByUsername("newuser")).willReturn(false);
            given(passwordService.encode("pass123")).willReturn("hashed_password");
            given(userRepository.save(any(User.class))).willAnswer(inv -> {
                User u = inv.getArgument(0);
                u.setId(100L);
                return u;
            });

            UserResponse response = userService.register(request);

            assertThat(response).isNotNull();
            assertThat(response.username()).isEqualTo("newuser");
            assertThat(response.role()).isEqualTo("CUSTOMER");
            assertThat(response.status()).isEqualTo("ACTIVE");
        }

        @Test
        @DisplayName("用户名重复应抛出异常")
        void shouldThrowWhenUsernameExists() {
            RegisterUserRequest request = new RegisterUserRequest(
                    "existing", "pass123", "pass123", "e@test.com", null, null);
            given(userRepository.existsByUsername("existing")).willReturn(true);

            assertThatThrownBy(() -> userService.register(request))
                    .isInstanceOf(DuplicateUsernameException.class);
            verify(userRepository, never()).save(any());
        }

        @Test
        @DisplayName("两次密码不一致应抛出异常")
        void shouldThrowWhenPasswordsMismatch() {
            RegisterUserRequest request = new RegisterUserRequest(
                    "newuser", "pass123", "pass456", "e@test.com", null, null);
            given(userRepository.existsByUsername("newuser")).willReturn(false);

            assertThatThrownBy(() -> userService.register(request))
                    .isInstanceOf(PasswordChangeException.class)
                    .hasMessageContaining("不一致");
        }
    }

    @Nested
    @DisplayName("用户登录")
    class Login {

        @Test
        @DisplayName("正常登录成功")
        void shouldLoginSuccessfully() {
            LoginRequest request = new LoginRequest("testuser", "pass123");
            given(userRepository.findByUsernameOrEmailOrPhone("testuser", "testuser", "testuser"))
                    .willReturn(Optional.of(activeUser));
            given(passwordService.matches("pass123", "encoded_password")).willReturn(true);

            UserResponse response = userService.login(request);

            assertThat(response).isNotNull();
            assertThat(response.username()).isEqualTo("testuser");
        }

        @Test
        @DisplayName("密码错误应抛出异常")
        void shouldThrowWhenPasswordWrong() {
            LoginRequest request = new LoginRequest("testuser", "wrongpass");
            given(userRepository.findByUsernameOrEmailOrPhone(anyString(), anyString(), anyString()))
                    .willReturn(Optional.of(activeUser));
            given(passwordService.matches("wrongpass", "encoded_password")).willReturn(false);

            assertThatThrownBy(() -> userService.login(request))
                    .isInstanceOf(InvalidCredentialsException.class);
        }

        @Test
        @DisplayName("账号不存在应抛出异常")
        void shouldThrowWhenUserNotFound() {
            LoginRequest request = new LoginRequest("nobody", "pass123");
            given(userRepository.findByUsernameOrEmailOrPhone(anyString(), anyString(), anyString()))
                    .willReturn(Optional.empty());

            assertThatThrownBy(() -> userService.login(request))
                    .isInstanceOf(InvalidCredentialsException.class);
        }

        @Test
        @DisplayName("禁用账号登录应抛出 AccountDisabledException")
        void shouldThrowWhenAccountDisabled() {
            LoginRequest request = new LoginRequest("disableduser", "pass123");
            given(userRepository.findByUsernameOrEmailOrPhone(anyString(), anyString(), anyString()))
                    .willReturn(Optional.of(disabledUser));

            assertThatThrownBy(() -> userService.login(request))
                    .isInstanceOf(AccountDisabledException.class)
                    .hasMessage("您的账号已经被禁用");
        }
    }
}
