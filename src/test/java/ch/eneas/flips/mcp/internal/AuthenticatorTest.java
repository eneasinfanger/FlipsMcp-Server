package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthenticatorTest {
    private final Authenticator authenticator = new Authenticator("secret", Set.of("https://example.com"));

    @Test
    void isAuthorized_whenTokenMatches_thenTrue() {
        // arrange
        Optional<String> header = Optional.of("Bearer secret");
        // act
        boolean authorized = authenticator.isAuthorized(header);
        // assert
        assertThat(authorized).isTrue();
    }

    @Test
    void isAuthorized_whenSchemeIsLowerCase_thenTrue() {
        // arrange
        Optional<String> header = Optional.of("bearer secret");
        // act
        boolean authorized = authenticator.isAuthorized(header);
        // assert
        assertThat(authorized).isTrue();
    }

    @Test
    void isAuthorized_whenTokenWrongOrMissing_thenFalse() {
        // arrange
        Optional<String> wrong = Optional.of("Bearer other");
        Optional<String> noScheme = Optional.of("secret");
        // act
        boolean wrongAuthorized = authenticator.isAuthorized(wrong);
        boolean noSchemeAuthorized = authenticator.isAuthorized(noScheme);
        boolean missingAuthorized = authenticator.isAuthorized(Optional.empty());
        // assert
        assertThat(wrongAuthorized).isFalse();
        assertThat(noSchemeAuthorized).isFalse();
        assertThat(missingAuthorized).isFalse();
    }

    @Test
    void isOriginAllowed_whenNoOrigin_thenTrue() {
        // arrange
        Optional<String> origin = Optional.empty();
        // act
        boolean allowed = authenticator.isOriginAllowed(origin);
        // assert
        assertThat(allowed).isTrue();
    }

    @Test
    void isOriginAllowed_whenOriginNotListed_thenFalse() {
        // arrange
        Optional<String> listed = Optional.of("https://example.com");
        Optional<String> other = Optional.of("https://evil.example");
        // act
        boolean listedAllowed = authenticator.isOriginAllowed(listed);
        boolean otherAllowed = authenticator.isOriginAllowed(other);
        // assert
        assertThat(listedAllowed).isTrue();
        assertThat(otherAllowed).isFalse();
    }

    @Test
    void constructor_whenTokenBlank_thenThrows() {
        // arrange
        String token = " ";
        // act
        var create = (org.assertj.core.api.ThrowableAssert.ThrowingCallable) () -> new Authenticator(token, Set.of());
        // assert
        assertThatThrownBy(create).isInstanceOf(IllegalArgumentException.class);
    }
}
