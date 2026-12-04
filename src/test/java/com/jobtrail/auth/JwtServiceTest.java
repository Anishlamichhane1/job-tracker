package com.jobtrail.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.jobtrail.config.JobTrailProperties;

/** Plain unit test: no Spring, no database. */
class JwtServiceTest {

    private static JwtService service(String secret, long hours) {
        return new JwtService(new JobTrailProperties(new JobTrailProperties.Jwt(secret, hours), null, 7, null));
    }

    private static User user(long id) {
        User u = new User("a@test.com", "hash");
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    @Test
    void roundTripsTheUserId() {
        JwtService jwt = service("any string at all, not base64! 1234567890", 1);
        assertThat(jwt.parseUserId(jwt.createToken(user(42)))).contains(42L);
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() {
        String token = service("first-secret-first-secret-first-secret", 1).createToken(user(1));
        assertThat(service("second-secret-second-secret-second-secret", 1).parseUserId(token)).isEmpty();
    }

    @Test
    void rejectsExpiredToken() {
        JwtService jwt = service("expiry-secret-expiry-secret-expiry-secret", 0); // lifetime 0 hours
        assertThat(jwt.parseUserId(jwt.createToken(user(1)))).isEmpty();
    }

    @Test
    void refusesShortSecret() {
        assertThatThrownBy(() -> service("too-short", 1)).isInstanceOf(IllegalStateException.class);
    }
}
