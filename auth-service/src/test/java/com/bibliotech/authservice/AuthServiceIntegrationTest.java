package com.bibliotech.authservice;

import com.bibliotech.authservice.dto.AuthResponse;
import com.bibliotech.authservice.dto.LoginRequest;
import com.bibliotech.authservice.dto.RegisterRequest;
import com.bibliotech.authservice.model.Role;
import com.bibliotech.authservice.repository.UserRepository;
import com.bibliotech.authservice.security.JwtUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@SuppressWarnings({"null", "unused"})
public class AuthServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtUtil jwtUtil;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Positive: Registration, JWT login, and token validation")
    void testRegistrationAndLogin() throws Exception {
        // 1. Register student
        RegisterRequest registerRequest = new RegisterRequest();
        registerRequest.setUsername("dhanya_student");
        registerRequest.setPassword("securePass123");
        registerRequest.setRole(Role.STUDENT);

        mockMvc.perform(post("/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isOk());

        // 2. Duplicate registration fails (400)
        mockMvc.perform(post("/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isBadRequest());

        // 3. Login with invalid password -> 401 Unauthorized
        LoginRequest invalidLogin = new LoginRequest();
        invalidLogin.setUsername("dhanya_student");
        invalidLogin.setPassword("wrongPassword");

        mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidLogin)))
                .andExpect(status().isUnauthorized());

        // 4. Valid login -> receives JWT token
        LoginRequest validLogin = new LoginRequest();
        validLogin.setUsername("dhanya_student");
        validLogin.setPassword("securePass123");

        MvcResult result = mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validLogin)))
                .andExpect(status().isOk())
                .andReturn();

        AuthResponse authResponse = objectMapper.readValue(
                result.getResponse().getContentAsString(),
                AuthResponse.class
        );

        assertNotNull(authResponse.getToken());

        // 5. Parse and validate claims
        javax.crypto.SecretKey key = io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                "bibliotechSuperSecretKeyForJWT2026ChangeThisBeforeSubmission".getBytes()
        );
        Claims claims = io.jsonwebtoken.Jwts.parserBuilder()
                .setSigningKey(key)
                .build()
                .parseClaimsJws(authResponse.getToken())
                .getBody();

        assertEquals("dhanya_student", claims.getSubject());
        assertEquals("STUDENT", claims.get("role", String.class));
    }

    @Test
    @DisplayName("Positive: Register librarian and verify role in token")
    void testRegisterLibrarian() throws Exception {
        RegisterRequest librarianReq = new RegisterRequest("librarian_admin", "adminPass123", Role.LIBRARIAN);

        mockMvc.perform(post("/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(librarianReq)))
                .andExpect(status().isOk());

        LoginRequest loginReq = new LoginRequest("librarian_admin", "adminPass123");
        MvcResult res = mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andReturn();

        AuthResponse authRes = objectMapper.readValue(res.getResponse().getContentAsString(), AuthResponse.class);
        assertEquals("LIBRARIAN", authRes.getRole());
    }

    @Test
    @DisplayName("Positive: Register faculty member and verify FACULTY role in JWT")
    void testRegisterFaculty() throws Exception {
        RegisterRequest facultyReq = new RegisterRequest("prof_sharma", "facultyPass123", Role.FACULTY);

        mockMvc.perform(post("/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(facultyReq)))
                .andExpect(status().isOk());

        LoginRequest loginReq = new LoginRequest("prof_sharma", "facultyPass123");
        MvcResult res = mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andReturn();

        AuthResponse authRes = objectMapper.readValue(res.getResponse().getContentAsString(), AuthResponse.class);
        assertEquals("FACULTY", authRes.getRole());
    }

    @Test
    @DisplayName("Negative: Registration validation fails on blank or short credentials (400)")
    void testRegisterValidationFailure() throws Exception {
        RegisterRequest invalidReq = new RegisterRequest("", "123", Role.STUDENT);

        mockMvc.perform(post("/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    @DisplayName("Negative: Login validation fails on blank username or password (400)")
    void testLoginValidationFailure() throws Exception {
        LoginRequest invalidLogin = new LoginRequest("", "");

        mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidLogin)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("Negative: Login with non-existent user returns 401 Unauthorized")
    void testLoginNonExistentUser() throws Exception {
        LoginRequest loginReq = new LoginRequest("non_existent_user", "password123");

        mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(containsString("Invalid username or password")));
    }
}
