package com.isport.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.isport.entity.User;
import com.isport.repository.UserRepository;
import com.isport.security.JwtService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProfilePhotoTest {
    private static final String PHOTO = "/api/users/me/photo";
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private JwtService jwt;

    private String account() {
        String id = UUID.randomUUID().toString();
        User user = users.save(new User(id, id + "@example.test", "hash"));
        return "Bearer " + jwt.generateToken(user.getId());
    }

    private byte[] image(String format, int width, int height) throws Exception {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, output);
        return output.toByteArray();
    }

    private ResultActions upload(String auth, byte[] bytes) throws Exception {
        return mvc.perform(multipart(HttpMethod.PUT, PHOTO)
            .file(new MockMultipartFile("photo", "avatar.png", "image/png", bytes))
            .header("Authorization", auth));
    }

    @Test
    void anonymousAccessIsRefused() throws Exception {
        mvc.perform(get(PHOTO)).andExpect(status().isUnauthorized());
        mvc.perform(delete(PHOTO)).andExpect(status().isUnauthorized());
        mvc.perform(multipart(HttpMethod.PUT, PHOTO).file("photo", image("png", 12, 12)))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void photoIsPrivateReplaceableAndDeletable() throws Exception {
        String owner = account();
        String other = account();
        mvc.perform(get(PHOTO).header("Authorization", owner)).andExpect(status().isNoContent());
        byte[] saved = upload(owner, image("jpeg", 1024, 800))
            .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andReturn().getResponse().getContentAsByteArray();
        var result = ImageIO.read(new ByteArrayInputStream(saved));
        assertEquals(512, result.getWidth());
        assertEquals(512, result.getHeight());
        mvc.perform(get(PHOTO).header("Authorization", other)).andExpect(status().isNoContent());
        mvc.perform(delete(PHOTO).header("Authorization", other)).andExpect(status().isNoContent());
        mvc.perform(get(PHOTO).header("Authorization", owner))
            .andExpect(status().isOk()).andExpect(content().bytes(saved));
        byte[] second = upload(owner, image("png", 50, 40)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        assertEquals(40, ImageIO.read(new ByteArrayInputStream(second)).getWidth());
        mvc.perform(get(PHOTO).header("Authorization", owner)).andExpect(content().bytes(second));
        mvc.perform(delete(PHOTO).header("Authorization", owner)).andExpect(status().isNoContent());
        mvc.perform(get(PHOTO).header("Authorization", owner)).andExpect(status().isNoContent());
    }

    @Test
    void invalidUploadsLeavePreviousPhotoIntact() throws Exception {
        String owner = account();
        byte[] saved = upload(owner, image("png", 32, 32)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        upload(owner, new byte[0]).andExpect(status().isBadRequest());
        upload(owner, "<svg/>".getBytes()).andExpect(status().isBadRequest());
        upload(owner, image("gif", 32, 32)).andExpect(status().isBadRequest());
        upload(owner, image("png", 8193, 1)).andExpect(status().isBadRequest());
        upload(owner, new byte[5 * 1024 * 1024 + 1]).andExpect(status().isPayloadTooLarge());
        mvc.perform(get(PHOTO).header("Authorization", owner)).andExpect(content().bytes(saved));
    }
}
