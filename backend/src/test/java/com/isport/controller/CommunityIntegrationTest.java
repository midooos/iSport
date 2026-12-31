package com.isport.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.isport.entity.Event;
import com.isport.entity.User;
import com.isport.repository.EventRepository;
import com.isport.repository.UserRepository;
import com.isport.security.JwtService;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CommunityIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired EventRepository events;
    @Autowired JwtService jwt;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    User admin, host, player, other;
    Event game;

    @BeforeEach
    void setUp() {
        admin=user();
        host=user();
        player=user();
        other=user();
        game=new Event("Double","Tennis",LocalDateTime.now().plusDays(2),"Tunis",2);
        game.setOrganizer(host);
        game.getParticipants().add(player);
        game.getParticipants().add(admin);
        events.saveAndFlush(game);
        db.update("insert into community_admin(slot,uid) values(1,?)",admin.getId());
    }

    @Test void savedGamesArePrivateAndDoNotRegisterYou() throws Exception {
        var path="/api/saved/"+game.getId();
        mvc.perform(get("/api/saved")).andExpect(status().isUnauthorized());
        for(int i=0;i<2;i++) as(other,put(path),Map.of("saved",true))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0]").value(game.getId()));
        as(player,get("/api/saved"),null).andExpect(jsonPath("$.length()").value(0));
        org.junit.jupiter.api.Assertions.assertFalse(game.getParticipants().contains(other));
        as(other,put(path),Map.of("saved",false)).andExpect(jsonPath("$.length()").value(0));
        as(other,put("/api/saved/0"),Map.of("saved",true)).andExpect(status().isNotFound());
    }

    private User user(){
        String name="test"+UUID.randomUUID().toString().substring(0,10);
        return users.save(new User(name,name+"@example.invalid","hash"));
    }
    private ResultActions as(User user,MockHttpServletRequestBuilder req,Object body) throws Exception {
        if(body!=null) req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        return mvc.perform(req.header("Authorization","Bearer "+jwt.generateToken(user.getId())));
    }
    private long created(ResultActions response) throws Exception {
        return json.readTree(response.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).get("id").asLong();
    }

    @Test void tournamentPortraitFollowsAuthorAndCurrentPrivacyEvenForOrganizer() throws Exception {
        String messages="/api/events/"+game.getId()+"/messages";
        String card="/api/players/"+player.getId();
        String thumbs="/api/players/portraits";
        var ids=java.util.List.of(player.getId(),host.getId(),player.getId());
        var upload=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(320,320,1),"png",upload);
        as(player,post(messages),Map.of("content","Je participe au tournoi")).andExpect(status().isCreated());
        as(player,multipart(org.springframework.http.HttpMethod.PUT,"/api/users/me/photo")
                .file("photo",upload.toByteArray()),null).andExpect(status().isOk());
        users.flush();
        as(host,get(messages),null).andExpect(jsonPath("$[0].author.id").value(player.getId()))
            .andExpect(jsonPath("$[0].author.login").value(player.getLogin()))
            .andExpect(jsonPath("$[0].author.email").doesNotExist());
        as(host,get(card),null).andExpect(status().isNotFound());
        as(host,post(thumbs),ids).andExpect(jsonPath("$").isEmpty());
        as(player,post(thumbs),ids).andExpect(jsonPath("$.length()").value(1));
        var settings=new java.util.HashMap<>(json.readValue(as(player,get("/api/settings"),null)
            .andReturn().getResponse().getContentAsByteArray(),new com.fasterxml.jackson.core.type.TypeReference<Map<String,Object>>(){}));
        settings.put("visible",true);
        as(player,put("/api/settings"),settings).andExpect(status().isOk());
        var data=json.readTree(as(host,post(thumbs),ids).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1)).andReturn().getResponse().getContentAsByteArray());
        var jpg=data.get(player.getId().toString());
        var image=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(jpg.binaryValue()));
        org.junit.jupiter.api.Assertions.assertEquals(112,image.getWidth());
        as(host,get(card),null).andExpect(jsonPath("$.login").value(player.getLogin()))
            .andExpect(jsonPath("$.portrait").value(jpg.asText())).andExpect(jsonPath("$.email").doesNotExist());
        as(host,post(thumbs),java.util.List.of(-1)).andExpect(status().isBadRequest());
        as(host,post(thumbs),java.util.stream.LongStream.rangeClosed(1,13).boxed().toList()).andExpect(status().isBadRequest());
        mvc.perform(post(thumbs).contentType(MediaType.APPLICATION_JSON).content("[1]")).andExpect(status().isUnauthorized());
        as(player,post("/api/players"),Map.of("action","block","id",host.getId())).andExpect(status().isOk());
        as(host,get(card),null).andExpect(status().isNotFound());
        as(host,post(thumbs),ids).andExpect(jsonPath("$").isEmpty());
        as(player,post("/api/players"),Map.of("action","unblock","id",host.getId())).andExpect(status().isOk());
        as(host,post(thumbs),ids).andExpect(jsonPath("$.length()").value(1));
        as(admin,post("/api/admin"),Map.of("kind","user","action","suspend","id",player.getId())).andExpect(status().isOk());
        as(host,get(card),null).andExpect(status().isNotFound());
        as(host,post(thumbs),ids).andExpect(jsonPath("$").isEmpty());
    }

    @Test void privateByDefaultAndServerControlledAdmin() throws Exception {
        as(other,get("/api/players"),null).andExpect(jsonPath("$").isEmpty());
        as(other,get("/api/admin"),null).andExpect(status().isForbidden());
        as(other,post("/api/admin"),Map.of("kind","user","action","suspend","id",host.getId())).andExpect(status().isForbidden());
        as(admin,post("/api/admin"),Map.of("kind","user","action","suspend","id",admin.getId())).andExpect(status().isForbidden());
        as(admin,post("/api/admin"),Map.of("kind","user","action","suspend","id",other.getId())).andExpect(status().isOk());
        as(other,get("/api/events"),null).andExpect(status().isUnauthorized());
        as(admin,get("/api/admin"),null).andExpect(jsonPath("$.people[0].email").doesNotExist());
    }

    @Test void queuePromotionAndLegacyInbox() throws Exception {
        String path="/api/events/"+game.getId();
        as(other,post(path+"/wait"),null).andExpect(jsonPath("$.waiting").value(true));
        as(player,post(path+"/leave"),null).andExpect(status().isOk());
        events.flush();
        as(other,get(path),null).andExpect(jsonPath("$.joined").value(true));
        as(other,get("/api/notifications"),null).andExpect(jsonPath("$").isEmpty());
        as(other,get("/api/notifications?community=true"),null).andExpect(jsonPath("$[0].type").value("MATCH"));
        as(other,get("/api/notifications/unread-count?community=true"),null).andExpect(jsonPath("$.unread").value(1));
    }

    @Test void moderationChecksMembershipAndRemovesUnread() throws Exception {
        String path="/api/events/"+game.getId()+"/messages";
        var sent=as(host,post(path),Map.of("content","Une question")).andExpect(status().isCreated());
        long id=json.readTree(sent.andReturn().getResponse().getContentAsByteArray()).get("id").asLong();
        var body=Map.of("kind","message","id",id,"reason","Message à vérifier");
        as(other,post("/api/reports"),body).andExpect(status().isNotFound());
        long report=created(as(player,post("/api/reports"),body));
        as(admin,post("/api/admin"),Map.of("kind","report","id",report,"action","hide")).andExpect(status().isOk());
        as(player,get("/api/events/messages/unread"),null).andExpect(jsonPath("$").isEmpty());
        as(player,get(path),null).andExpect(jsonPath("$").isEmpty());
    }

    @Test void venueApprovalSlotExclusivityAndPrivacy() throws Exception {
        long club=created(as(host,post("/api/venues"),Map.of("name","Club","location","Tunis","sport","Padel","price",40)));
        as(other,get("/api/venues"),null).andExpect(jsonPath("$.places").isEmpty());
        as(admin,post("/api/admin"),Map.of("id",club,"kind","venue","action","active")).andExpect(status().isOk());
        var body=Map.of("id",club,"start",LocalDateTime.now().plusDays(1).withNano(0).withSecond(0).toString(),"minutes",90);
        long slot=created(as(host,post("/api/slots"),body));
        as(host,post("/api/slots"),body).andExpect(status().isConflict());
        as(player,put("/api/slots"),Map.of("action","book","id",slot)).andExpect(status().isOk());
        as(other,put("/api/slots"),Map.of("action","book","id",slot)).andExpect(status().isConflict());
        as(other,get("/api/venues"),null).andExpect(jsonPath("$.places[0].slots[0].login").doesNotExist());
        as(host,get("/api/venues"),null).andExpect(jsonPath("$.places[0].slots[0].login").value(player.getLogin()));
        as(player,put("/api/slots"),Map.of("action","pay","id",slot)).andExpect(status().isForbidden());
    }
}
