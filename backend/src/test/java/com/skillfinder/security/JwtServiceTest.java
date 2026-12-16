package com.skillfinder.security;
import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
class JwtServiceTest {
private final JwtService jwt=new JwtService("test-secret-key-that-is-at-least-32-bytes-long",60);
@Test void generatedTokenContainsEmail(){String token=jwt.generate("user@example.com");assertEquals("user@example.com",jwt.extractEmail(token));}
@Test void invalidTokenIsRejected(){assertThrows(RuntimeException.class,()->jwt.extractEmail("not-a-valid-token"));}
@Test void shortSecretIsRejected(){assertThrows(IllegalArgumentException.class,()->new JwtService("short",60));}
}