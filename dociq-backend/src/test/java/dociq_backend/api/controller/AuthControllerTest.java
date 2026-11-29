package dociq_backend.api.controller;

import dociq_backend.api.exception.DuplicateResourceException;
import dociq_backend.api.security.JwtAuthenticationEntryPoint;
import dociq_backend.api.security.JwtService;
import dociq_backend.application.dto.request.RegisterRequest;
import dociq_backend.application.dto.response.AuthResponse;
import dociq_backend.application.service.AuthService;
import dociq_backend.config.SecurityConfig;
import dociq_backend.domain.enums.Profession;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-layer test: real routing, JSON, @Valid, security and GlobalExceptionHandler;
 * AuthService is a Mockito mock living in the Spring context.
 */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class}) // the slice doesn't load our security setup on its own
class AuthControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AuthService authService;

    // Only needed so the JwtFilter bean (picked up by the slice) can be built.
    @MockitoBean
    JwtService jwtService;
    @MockitoBean
    UserDetailsService userDetailsService;

    @Test
    void register_returns201() throws Exception {
        when(authService.register(any(RegisterRequest.class))).thenReturn(new AuthResponse(
                UUID.randomUUID(), "a@b.com", Profession.PERSON,
                "access", "refresh", "Bearer", 900L, "ok"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("a@b.com"))
                .andExpect(jsonPath("$.accessToken").value("access"));
    }

    @Test
    void register_returns409_whenEmailTaken() throws Exception {
        when(authService.register(any())).thenThrow(new DuplicateResourceException("Email already in use"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.com\",\"password\":\"password123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Email already in use"));
    }

    @Test
    void register_returns400_andNeverCallsService_whenEmailInvalid() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"password123\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }
}
