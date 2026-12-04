package com.jobtrail.auth;

import java.util.Locale;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jobtrail.auth.AuthDtos.AuthResponse;
import com.jobtrail.auth.AuthDtos.LoginRequest;
import com.jobtrail.auth.AuthDtos.RegisterRequest;
import com.jobtrail.auth.AuthDtos.UserDto;
import com.jobtrail.common.ConflictException;
import com.jobtrail.common.NotFoundException;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    /** A real BCrypt hash of a random value, used when the email doesn't exist (see login). */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.dummyHash = passwordEncoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        if (users.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists");
        }
        // BCrypt adds a random salt and is deliberately slow, so leaked hashes are hard to crack.
        User user = users.save(new User(email, passwordEncoder.encode(request.password())));
        return new AuthResponse(jwtService.createToken(user), UserDto.from(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = users.findByEmail(normalize(request.email())).orElse(null);
        // Always run one BCrypt check, even for an unknown email, so both cases take the same time.
        // Together with the identical error message, attackers can't use login to find out who has an account.
        String hash = user != null ? user.getPasswordHash() : dummyHash;
        boolean passwordOk = passwordEncoder.matches(request.password(), hash);
        if (user == null || !passwordOk) {
            throw new BadCredentialsException("Invalid email or password");
        }
        return new AuthResponse(jwtService.createToken(user), UserDto.from(user));
    }

    @Transactional(readOnly = true)
    public UserDto me(Long userId) {
        return users.findById(userId).map(UserDto::from)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
