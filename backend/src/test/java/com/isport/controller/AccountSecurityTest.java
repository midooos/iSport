package com.isport.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.isport.entity.User;
import com.isport.repository.UserRepository;
import com.isport.security.JwtService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtService jwt;
    private User user;
    private String token;
    private final String original = UUID.randomUUID().toString();

    @BeforeEach
    void prepare() {
        String name = UUID.randomUUID().toString();
        user = users.save(new User(name, name + "@example.org", encoder.encode(original)));
        token = "Bearer " + jwt.generateToken(user.getId());
    }

    @Test
    void accepteSesPropresCoordonneesMaisPasLeLoginDunAutre() throws Exception {
        String body = """
            {"login":" %s ","email":"%s","id":0}
            """;
        mvc.perform(put("/api/users/me").header("Authorization", token).contentType("application/json")
                .content(body.formatted(user.getLogin(), user.getEmail().toUpperCase())))
            .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(user.getEmail()))
            .andExpect(jsonPath("$.id").value(user.getId())).andExpect(jsonPath("$.passwordHash").doesNotExist());
        String taken = UUID.randomUUID().toString();
        users.save(new User(taken, taken + "@example.org", "hash"));
        mvc.perform(put("/api/users/me").header("Authorization", token).contentType("application/json")
                .content(body.formatted(taken, user.getEmail())))
            .andExpect(status().isConflict());
    }

    private ResultActions change(String oldValue, String next) throws Exception {
        return mvc.perform(put("/api/users/me/password").header("Authorization", token)
            .contentType("application/json").content("""
                {"currentPassword":"%s","newPassword":"%s","confirmPassword":"%s"}
                """.formatted(oldValue, next, next)));
    }

    @Test
    void exigeLeMotDePasseActuelEtStockeSeulementLeHash() throws Exception {
        String next = UUID.randomUUID().toString();
        change(original, "é".repeat(37)).andExpect(status().isBadRequest());
        change(next, original).andExpect(status().isBadRequest());
        change(original, next).andExpect(status().isNoContent()).andExpect(content().string(""));
        change(original, next).andExpect(status().isBadRequest());
        String hash = users.findById(user.getId()).orElseThrow().getPasswordHash();
        assertThat(hash).isNotEqualTo(next);
        assertThat(encoder.matches(next, hash)).isTrue();
    }
}
