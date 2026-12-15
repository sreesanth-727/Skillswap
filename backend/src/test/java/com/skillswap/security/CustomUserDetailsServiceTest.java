package com.skillswap.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.skillswap.entity.User;
import com.skillswap.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

class CustomUserDetailsServiceTest {

    @Test
    void loadsUserPrincipalByNormalizedEmail() {
        UserRepository userRepository = mock(UserRepository.class);
        User user = new User("Arun Kumar", "arun@example.com", "$2a$10$hashed");
        ReflectionTestUtils.setField(user, "id", 10L);
        when(userRepository.findByEmailIgnoreCase("arun@example.com")).thenReturn(Optional.of(user));

        CustomUserDetailsService service = new CustomUserDetailsService(userRepository);
        UserPrincipal principal = (UserPrincipal) service.loadUserByUsername("  arun@example.com  ");

        assertEquals(10L, principal.getId());
        assertEquals("arun@example.com", principal.getUsername());
        assertEquals("Arun Kumar", principal.getFullName());
        assertEquals("$2a$10$hashed", principal.getPassword());
    }

    @Test
    void missingOrBlankEmailThrowsUsernameNotFound() {
        UserRepository userRepository = mock(UserRepository.class);
        when(userRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());

        CustomUserDetailsService service = new CustomUserDetailsService(userRepository);

        assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("missing@example.com"));
        assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("   "));
    }
}
