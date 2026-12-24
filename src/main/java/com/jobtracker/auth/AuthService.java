package com.jobtracker.auth;

import com.jobtracker.common.EmailAlreadyUsedException;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokens;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokens) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
    }

    public UserResponse register(RegisterRequest request) {
        String email = normalise(request.email());
        if (users.existsByEmail(email)) {
            throw new EmailAlreadyUsedException();
        }
        try {
            User user = users.saveAndFlush(new User(email, passwordEncoder.encode(request.password())));
            return new UserResponse(user.getId(), user.getEmail());
        } catch (DataIntegrityViolationException e) {
            // Another request inserted the same email after the check above; the unique constraint caught it.
            throw new EmailAlreadyUsedException();
        }
    }

    public TokenResponse login(LoginRequest request) {
        // One message for both cases, so login does not reveal which emails are registered.
        User user = users.findByEmail(normalise(request.email()))
                .filter(found -> passwordEncoder.matches(request.password(), found.getPasswordHash()))
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));
        return tokens.issueFor(user.getId());
    }

    private static String normalise(String email) {
        return email.toLowerCase(Locale.ROOT);
    }
}
