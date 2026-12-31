package com.isport.community;

import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.isport.repository.UserRepository;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SignupTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired UserRepository users;
    @MockitoBean CodeDelivery mail;

    final String email="firstplayer@example.org";
    final String pass="a-test-pass-123";
    final String relay="https://script.google.com/macros/s/abcdefghijklmnopqrstuvwxyz/exec";
    final Map<String,String> form=Map.of("email",email,"login","firstplayer","password",pass,"confirmPassword",pass);
    @BeforeEach void setup() {
        db.update("insert into identity_config(slot,mail_url) values (1,?)",relay);
    }
    ResultActions send(String path,Map<String,String> body) throws Exception {
        return mvc.perform(post("/api/auth/"+path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)));
    }
    String begin() throws Exception {
        var response=send("register",form).andExpect(status().isAccepted())
            .andExpect(jsonPath("$.token").doesNotExist()).andExpect(jsonPath("$.code").doesNotExist());
        return json.readTree(response.andReturn().getResponse().getContentAsByteArray()).get("challenge").asText();
    }
    String delivered() {
        var code=ArgumentCaptor.forClass(String.class);
        verify(mail).send(eq(relay),eq(email),code.capture());
        return code.getValue();
    }
    ResultActions finish(String key,String code) throws Exception {
        return send("register/verify",Map.of("challenge",key,"code",code));
    }
    @Test void confirmationBeforeLoginAndOnlyOnce() throws Exception {
        String key=begin(), code=delivered();
        assertFalse(users.existsByEmail(email));
        send("login",form).andExpect(status().is4xxClientError());
        send("register",form).andExpect(status().isTooManyRequests());
        finish(key,code).andExpect(status().isCreated()).andExpect(jsonPath("$.token").doesNotExist());
        assertEquals(email,db.queryForObject("select verified_email from identity_accounts where verified_email=?",String.class,email));
        finish(key,code).andExpect(status().isBadRequest());
        send("login",form).andExpect(status().isOk());
    }
    @Test void blocksAfterFiveErrors() throws Exception {
        String key=begin(), code=delivered();
        String bad=code.equals("000000")?"123456":"000000";
        for(int i=0;i<5;i++) finish(key,bad).andExpect(status().isBadRequest());
        finish(key,code).andExpect(status().isBadRequest());
        assertFalse(users.existsByEmail(email));
    }
    @Test void refusesExpiredAndReplacesOldCodes() throws Exception {
        String key=begin(), code=delivered();
        db.update("update signup_requests set expires_at=0 where challenge=?",key);
        finish(key,code).andExpect(status().isBadRequest());
        db.update("delete from identity_mail_limits");
        assertNotEquals(key,begin());
        finish(key,code).andExpect(status().isBadRequest());
        assertFalse(users.existsByEmail(email));
    }
    @Test void noAccountIfDeliveryFails() throws Exception {
        doThrow(CodeDelivery.unavailable()).when(mail).send(any(),any(),any());
        send("register",form).andExpect(status().isServiceUnavailable());
        assertFalse(users.existsByEmail(email));
        assertEquals(0,db.queryForObject("select count(*) from signup_requests where email=?",Integer.class,email));
    }

    @MockitoBean FirebaseVerification firebase;
    final String key="AIza"+"Z".repeat(35);

    String requestLink() throws Exception {
        db.update("update identity_config set firebase_key=?,mail_url=null where slot=1",key);
        mvc.perform(get("/api/auth/options")).andExpect(jsonPath("$.emailLinks").value(true))
            .andExpect(jsonPath("$.firebaseKey").doesNotExist());
        assertEquals("email-link",begin());
        var proof=ArgumentCaptor.forClass(String.class);
        verify(firebase).send(eq(key),eq(email),proof.capture());
        verifyNoInteractions(mail);
        return proof.getValue();
    }

    ResultActions confirm(String proof,String password) throws Exception {
        return send("register/confirm",Map.of("proof",proof,"password",password));
    }

    @Test void linkRequiresPasswordVerifiedProviderAndOneTimeProof() throws Exception {
        String proof=requestLink();
        assertFalse(users.existsByEmail(email));
        send("login",form).andExpect(status().is4xxClientError());
        confirm("a".repeat(43),pass).andExpect(status().isBadRequest());
        confirm(proof,"wrong").andExpect(status().isBadRequest());
        verify(firebase,never()).check(any(),any());
        doThrow(CodeDelivery.unavailable()).doNothing().when(firebase).check(key,email);
        confirm(proof,pass).andExpect(status().isServiceUnavailable());
        assertFalse(users.existsByEmail(email));
        confirm(proof,pass).andExpect(status().isCreated()).andExpect(jsonPath("$.token").doesNotExist());
        assertEquals(email,db.queryForObject("select verified_email from identity_accounts where verified_email=?",String.class,email));
        confirm(proof,pass).andExpect(status().isBadRequest());
        send("login",form).andExpect(status().isOk());
    }

    @Test void replacingLinkRevokesFirstAndCannotBypassThroughCode() throws Exception {
        String proof=requestLink();
        send("register",form).andExpect(status().isTooManyRequests());
        db.update("delete from identity_mail_limits");
        begin();
        confirm(proof,pass).andExpect(status().isBadRequest());
        finish("email-link","123456").andExpect(status().isBadRequest());
        assertFalse(users.existsByEmail(email));
    }

    @Test void invalidOrUnavailableFirebaseNeverDowngradesSignup() throws Exception {
        db.update("update identity_config set firebase_key='broken' where slot=1");
        send("register",form).andExpect(status().isServiceUnavailable());
        db.update("update identity_config set firebase_key=? where slot=1",key);
        doThrow(CodeDelivery.unavailable()).when(firebase).send(any(),any(),any());
        send("register",form).andExpect(status().isServiceUnavailable());
        verifyNoInteractions(mail);
        assertFalse(users.existsByEmail(email));
        assertEquals(0,db.queryForObject("select count(*) from signup_requests where email=?",Integer.class,email));
    }

    @Test void invalidatesLinkAfterFivePasswordErrors() throws Exception {
        String proof=requestLink();
        for (int i=0;i<5;i++) confirm(proof,"incorrect").andExpect(status().isBadRequest());
        confirm(proof,pass).andExpect(status().isBadRequest());
        assertFalse(users.existsByEmail(email));
    }

    @Test void expiredLinkCannotCreateAccount() throws Exception {
        String proof=requestLink();
        db.update("update signup_requests set expires_at=0 where email=?",email);
        confirm(proof,pass).andExpect(status().isBadRequest());
        assertFalse(users.existsByEmail(email));
    }
}
