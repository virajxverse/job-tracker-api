package com.jobtracker.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jobtracker.common.EmailAlreadyUsedException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private TokenService tokens;

    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(users, passwordEncoder, tokens);
    }

    @Test
    void registerStoresLowerCasedEmailAndHashedPassword() {
        when(passwordEncoder.encode("s3cretpass")).thenReturn("hashed");
        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> withId(invocation.getArgument(0), 7L));

        UserResponse response = service.register(new RegisterRequest("Asha@Example.COM", "s3cretpass"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("asha@example.com");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("hashed");
        assertThat(response).isEqualTo(new UserResponse(7L, "asha@example.com"));
    }

    @Test
    void registerRejectsEmailThatIsAlreadyUsed() {
        when(users.existsByEmail("asha@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest("asha@example.com", "s3cretpass")))
                .isInstanceOf(EmailAlreadyUsedException.class);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void registerReportsConflictWhenTwoRequestsRaceForTheSameEmail() {
        when(passwordEncoder.encode("s3cretpass")).thenReturn("hashed");
        when(users.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("unique"));

        assertThatThrownBy(() -> service.register(new RegisterRequest("asha@example.com", "s3cretpass")))
                .isInstanceOf(EmailAlreadyUsedException.class);
    }

    @Test
    void loginReturnsTokenForCorrectPassword() {
        User user = withId(new User("asha@example.com", "hashed"), 7L);
        TokenResponse token = new TokenResponse("jwt", "Bearer", 3600);
        when(users.findByEmail("asha@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("s3cretpass", "hashed")).thenReturn(true);
        when(tokens.issueFor(7L)).thenReturn(token);

        assertThat(service.login(new LoginRequest("ASHA@example.com", "s3cretpass"))).isEqualTo(token);
    }

    @Test
    void loginRejectsWrongPassword() {
        when(users.findByEmail("asha@example.com"))
                .thenReturn(Optional.of(new User("asha@example.com", "hashed")));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> service.login(new LoginRequest("asha@example.com", "wrong")))
                .isInstanceOf(BadCredentialsException.class);
        verify(tokens, never()).issueFor(any());
    }

    @Test
    void loginRejectsUnknownEmail() {
        when(users.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("nobody@example.com", "s3cretpass")))
                .isInstanceOf(BadCredentialsException.class);
        verify(tokens, never()).issueFor(any());
    }

    private static User withId(User user, Long id) {
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
