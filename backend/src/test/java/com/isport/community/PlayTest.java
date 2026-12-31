package com.isport.community;

import static org.assertj.core.api.Assertions.*;
import com.isport.entity.User;
import com.isport.exception.ApiException;
import com.isport.repository.UserRepository;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PlayTest {
    @Autowired PlayController play;
    @Autowired VenueController venues;
    @Autowired PlayerController profiles;
    @Autowired UserRepository users;
    @Autowired CommunityStore db;
    long a,b,c,d,owner,slot;
    String start;
    long player(){
        return users.saveAndFlush(new User("p"+UUID.randomUUID(),UUID.randomUUID()+"@example.org","hash")).getId();
    }
    @BeforeEach void prepare(){
        a=player();b=player();c=player();d=player();owner=player();
        start=CommunityStore.now().plusDays(1).withSecond(0).withNano(0).toString();
        long venue=db.insert("insert into community_venues(owner_id,name,location,sport,price,status) values(?,?,?,?,?,'active')",
            owner,"Club","Ariana","Football",85);
        slot=(long)((Map<?,?>)venues.slot(owner,Map.of("id",venue,"minutes",60,"start",start))).get("id");
    }
    long create(long uid,int seats){
        return play.create(uid,Map.of("sport","Football","location","Ariana","start",start,"seats",seats,
            "capacity",10,"budget",10,"slot",slot)).get("id");
    }
    void join(long uid,long game,int count){
        play.change(uid,Map.of("id",game,"action","join","seats",count,"budget",10));
    }
    void book(long uid,long game){
        play.change(uid,Map.of("id",game,"action","book","slot",slot,"price",85));
    }
    @Test void keepsPartiesTogether(){
        assertThat(PlayController.teams(List.of(3,2,4,1),5)).isEqualTo(List.of(List.of(3,2),List.of(4,1)));
        assertThat(PlayController.teams(List.of(2,2,3,3),5)).isEqualTo(List.of(List.of(2,3),List.of(2,3)));
        assertThat(PlayController.teams(List.of(3,3,3),5)).isEmpty();
        long g=create(a,3);
        join(b,g,3);
        assertThatThrownBy(()->join(c,g,3)).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->book(a,g)).isInstanceOf(ApiException.class);
        join(c,g,2);join(d,g,2);
        assertThatThrownBy(()->join(owner,g,1)).isInstanceOf(ApiException.class);
    }
    @Test void realReservationOnlyOnceAndOwnerCanRelease(){
        long g=create(a,5), other=create(c,5);
        join(b,g,5);join(d,other,5);
        assertThatThrownBy(()->book(b,g)).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->play.change(a,Map.of("action","book","id",g,"slot",slot,"price",84))).isInstanceOf(ApiException.class);
        book(a,g);
        assertThatThrownBy(()->book(c,other)).isInstanceOf(ApiException.class);
        assertThat(play.board(owner).get("owner").toString()).contains("bookings=1","amount=85","settled=0");
        assertThat(play.board(a).get("games").toString()).contains("booked=true");
        assertThat(play.board(c).get("games").toString()).contains("lost=true");
        assertThat(play.board(b).get("games").toString()).contains("side=B");
        assertThat(play.board(a).get("games").toString()).contains("side=A");
        assertThatThrownBy(()->play.change(d,Map.of("action","detach","id",other))).isInstanceOf(ApiException.class);
        play.change(c,Map.of("action","detach","id",other));
        venues.reserve(owner,Map.of("id",slot,"action","cancel"));
        assertThat((List<?>)play.board(owner).get("owner")).isEmpty();
        book(c,other);
        play.change(c,Map.of("action","release","id",other));
        play.change(d,Map.of("action","leave","id",other));
        play.change(c,Map.of("action","cancel","id",other));
        assertThatThrownBy(()->join(d,other,2)).isInstanceOf(ApiException.class);
    }
    @Test void noDoubleCommitmentOrOverBudget(){
        long g=create(a,2);
        assertThatThrownBy(()->create(a,1)).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->play.change(b,Map.of("id",g,"action","join","budget",9,"seats",2))).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->create(b,6)).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->play.change(b,Map.of("id",g,"action","cancel"))).isInstanceOf(ApiException.class);
    }
    @Test void privateAndBlockedPlayersNeverDiscloseSettings(){
        assertThatThrownBy(()->profiles.player(b,a)).isInstanceOf(ApiException.class);
        profiles.save(a,new Community.Settings("Ariana","Football","Loisir","Test",List.of(1),"18:00",true,false,true,true,true,true));
        assertThat(profiles.player(b,a)).containsEntry("city","Ariana").doesNotContainKeys("attendance","email","messages","social");
        profiles.save(b,new Community.Settings("Tunis","Padel","Loisir","",List.of(),"19:00",true,true,true,true,true,true));
        long g=create(a,1);
        db.sql.update("insert into community_links(uid,target,state) values(?,?,'blocked')",a,b);
        assertThatThrownBy(()->profiles.player(b,a)).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->profiles.player(a,b)).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->join(b,g,1)).isInstanceOf(ApiException.class);
        assertThat((List<?>)play.board(b).get("games")).isEmpty();
        db.sql.update("update community_accounts set suspended=true where uid=?",a);
        assertThatThrownBy(()->profiles.player(c,a)).isInstanceOf(ApiException.class);
    }
}
