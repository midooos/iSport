package com.isport.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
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
class ProfileUpdateTest {

    private static final String ANCIEN_MOT_DE_PASSE = "ancien-mdp-123";
    private static final String NOUVEAU_MOT_DE_PASSE = "nouveau-mdp-456";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String suffix;
    private User user;
    private String token;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        user = userRepository.save(new User("user" + suffix, "user" + suffix + "@mail.com",
            passwordEncoder.encode(ANCIEN_MOT_DE_PASSE)));
        token = "Bearer " + jwtService.generateToken(user.getId());
    }

    private ResultActions modifierProfil(String authorization, String login, String email) throws Exception {
        var request = put("/api/users/me")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{ \"login\": \"" + login + "\", \"email\": \"" + email + "\" }");
        if (authorization != null) {
            request = request.header("Authorization", authorization);
        }
        return mockMvc.perform(request);
    }

    private ResultActions changerMotDePasse(String authorization, String actuel, String nouveau, String confirmation)
            throws Exception {
        var request = put("/api/users/me/password")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{ \"currentPassword\": \"" + actuel + "\", \"newPassword\": \"" + nouveau
                + "\", \"confirmPassword\": \"" + confirmation + "\" }");
        if (authorization != null) {
            request = request.header("Authorization", authorization);
        }
        return mockMvc.perform(request);
    }

    private ResultActions seConnecter(String email, String motDePasse) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{ \"email\": \"" + email + "\", \"password\": \"" + motDePasse + "\" }"));
    }

    @Test
    void modifierLeProfilRenvoieLesNouvellesInformationsSansMotDePasse() throws Exception {
        modifierProfil(token, "nouveau" + suffix, "nouveau" + suffix + "@mail.com")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(user.getId()))
            .andExpect(jsonPath("$.login").value("nouveau" + suffix))
            .andExpect(jsonPath("$.email").value("nouveau" + suffix + "@mail.com"))
            .andExpect(content().string(not(containsString("password"))));
    }

    @Test
    void laModificationDuProfilEstEnregistree() throws Exception {
        modifierProfil(token, "nouveau" + suffix, "nouveau" + suffix + "@mail.com")
            .andExpect(status().isOk());

        seConnecter("nouveau" + suffix + "@mail.com", ANCIEN_MOT_DE_PASSE)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.user.login").value("nouveau" + suffix));
    }

    @Test
    void emailInvalideRenvoie400() throws Exception {
        modifierProfil(token, "user" + suffix, "pas-un-email")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("L'email n'est pas valide"));
    }

    @Test
    void loginVideRenvoie400() throws Exception {
        modifierProfil(token, "  ", "user" + suffix + "@mail.com")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Le login est obligatoire"));
    }

    @Test
    void emailDejaUtiliseRenvoie409() throws Exception {
        User autre = userRepository.save(new User("autre" + suffix, "autre" + suffix + "@mail.com", "hash"));

        modifierProfil(token, "user" + suffix, autre.getEmail())
            .andExpect(status().isConflict());
    }

    @Test
    void modifierLeProfilSansTokenRenvoie401() throws Exception {
        modifierProfil(null, "user" + suffix, "user" + suffix + "@mail.com")
            .andExpect(status().isUnauthorized());
    }

    @Test
    void changerLeMotDePasseFonctionne() throws Exception {
        changerMotDePasse(token, ANCIEN_MOT_DE_PASSE, NOUVEAU_MOT_DE_PASSE, NOUVEAU_MOT_DE_PASSE)
            .andExpect(status().is2xxSuccessful());

        seConnecter(user.getEmail(), NOUVEAU_MOT_DE_PASSE).andExpect(status().isOk());
        seConnecter(user.getEmail(), ANCIEN_MOT_DE_PASSE).andExpect(status().isUnauthorized());
    }

    @Test
    void mauvaisMotDePasseActuelRenvoie400() throws Exception {
        changerMotDePasse(token, "mauvais-mdp-000", NOUVEAU_MOT_DE_PASSE, NOUVEAU_MOT_DE_PASSE)
            .andExpect(status().isBadRequest());

        seConnecter(user.getEmail(), ANCIEN_MOT_DE_PASSE).andExpect(status().isOk());
    }

    @Test
    void nouveauMotDePasseTropCourtRenvoie400() throws Exception {
        changerMotDePasse(token, ANCIEN_MOT_DE_PASSE, "court", "court")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Le mot de passe doit contenir au moins 8 caractères"));
    }

    @Test
    void confirmationDifferenteRenvoie400() throws Exception {
        changerMotDePasse(token, ANCIEN_MOT_DE_PASSE, NOUVEAU_MOT_DE_PASSE, "autre-mdp-789")
            .andExpect(status().isBadRequest());

        seConnecter(user.getEmail(), ANCIEN_MOT_DE_PASSE).andExpect(status().isOk());
    }

    @Test
    void changerLeMotDePasseSansTokenRenvoie401() throws Exception {
        changerMotDePasse(null, ANCIEN_MOT_DE_PASSE, NOUVEAU_MOT_DE_PASSE, NOUVEAU_MOT_DE_PASSE)
            .andExpect(status().isUnauthorized());
    }
}
