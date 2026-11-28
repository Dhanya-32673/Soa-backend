package com.klu;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.klu.entity.User;
import com.klu.repository.UserRepository;
import com.klu.security.JwtUtil;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.SecretKey;
import java.util.Date;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class UserServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtUtil jwtUtil;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String studentToken;
    private String librarianToken;

    private String createToken(String username, String role) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + 3600000);
        SecretKey key = Keys.hmacShaKeyFor(
                "bibliotechSuperSecretKeyForJWT2026ChangeThisBeforeSubmission".getBytes()
        );
        return "Bearer " + io.jsonwebtoken.Jwts.builder()
                .setSubject(username)
                .claim("role", role)
                .setIssuedAt(now)
                .setExpiration(expiry)
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        studentToken = createToken("student_dhanya", "STUDENT");
        librarianToken = createToken("librarian_admin", "LIBRARIAN");
    }

    @Test
    @DisplayName("Positive: Add user with valid fields succeeds (200)")
    void testAddUserSuccess() throws Exception {
        User user = new User(null, "Dhanya Student", "dhanya@klu.ac.in");

        mockMvc.perform(post("/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").exists())
                .andExpect(jsonPath("$.name").value("Dhanya Student"))
                .andExpect(jsonPath("$.email").value("dhanya@klu.ac.in"));

        assertEquals(1, userRepository.count());
    }

    @Test
    @DisplayName("Positive: Get user by ID with valid token succeeds (200)")
    void testGetUserById() throws Exception {
        User saved = userRepository.save(new User(null, "Alice Johnson", "alice@example.com"));

        mockMvc.perform(get("/users/" + saved.getUserId())
                .header("Authorization", studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice Johnson"))
                .andExpect(jsonPath("$.email").value("alice@example.com"));
    }

    @Test
    @DisplayName("Positive: Librarian gets all users and updates user (200)")
    void testGetAllUsersAndUpdate() throws Exception {
        User saved = userRepository.save(new User(null, "Bob Smith", "bob@example.com"));

        // Get all users as librarian
        mockMvc.perform(get("/users")
                .header("Authorization", librarianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Update user
        User updatePayload = new User(null, "Bob Updated", "bob.updated@example.com");
        mockMvc.perform(put("/users/" + saved.getUserId())
                .header("Authorization", librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updatePayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bob Updated"))
                .andExpect(jsonPath("$.email").value("bob.updated@example.com"));
    }

    @Test
    @DisplayName("Positive: Librarian deletes user (200)")
    void testDeleteUser() throws Exception {
        User saved = userRepository.save(new User(null, "Charlie Brown", "charlie@example.com"));

        mockMvc.perform(delete("/users/" + saved.getUserId())
                .header("Authorization", librarianToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("deleted successfully")));

        assertFalse(userRepository.existsById(saved.getUserId()));
    }

    @Test
    @DisplayName("Negative: Add user with blank name or invalid email returns 400 Bad Request")
    void testValidationFailure() throws Exception {
        User invalidUser = new User(null, "", "not-a-valid-email");

        mockMvc.perform(post("/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidUser)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    @DisplayName("Negative: Non-existent user lookup returns 404 Not Found")
    void testUserNotFound() throws Exception {
        mockMvc.perform(get("/users/999999")
                .header("Authorization", studentToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value(containsString("User not found")));
    }

    @Test
    @DisplayName("Negative: Non-existent user deletion returns 404 Not Found")
    void testDeleteNonExistentUser() throws Exception {
        mockMvc.perform(delete("/users/999999")
                .header("Authorization", librarianToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("Security: Missing token returns 401 Unauthorized")
    void testMissingTokenUnauthorized() throws Exception {
        mockMvc.perform(get("/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    @DisplayName("Security: Student role attempting administrative operation returns 403 Forbidden")
    void testStudentRoleForbiddenOnAdminEndpoints() throws Exception {
        // Student cannot list all users
        mockMvc.perform(get("/users")
                .header("Authorization", studentToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));

        // Student cannot delete users
        mockMvc.perform(delete("/users/1")
                .header("Authorization", studentToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }
}

