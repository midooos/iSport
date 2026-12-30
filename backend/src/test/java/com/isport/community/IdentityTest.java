package com.isport.community;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.isport.dto.UpdateProfileRequest;
import com.isport.entity.User;
import com.isport.exception.ApiException;
import com.isport.repository.UserRepository;
import com.isport.service.UserService;
import io.jsonwebtoken.Jwts;
import java.security.interfaces.RSAPublicKey;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class IdentityTest {
    @Autowired Identities ids;
    @Autowired UserRepository users;
    @Autowired UserService profiles;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    private User u;

    @BeforeEach void setup() {
        db.update("insert into identity_config(slot,google_client,mail_url) values(1,'test','https://script.google.com/macros/s/12345678901234567890123/exec')");
        u=users.saveAndFlush(new User("a"+UUID.randomUUID(), UUID.randomUUID()+"@example.org","hash"));
    }

    @Test void codeIsBoundAndSingleUse() {
        var mail=ids.issue(u.getId());
        assertThat(mail.email()).isEqualTo(u.getEmail());
        assertThat(mail.code()).matches("[0-9]{6}");
        assertThat(ids.verify(u.getId(),mail.code()).emailVerified()).isTrue();
        assertThatThrownBy(()->ids.verify(u.getId(),mail.code())).isInstanceOf(ApiException.class);
        String old=u.getEmail();
        profiles.updateProfile(u.getId(),new UpdateProfileRequest(u.getLogin(),"new@example.org"));
        profiles.updateProfile(u.getId(),new UpdateProfileRequest(u.getLogin(),old));
        assertThat(ids.state(u.getId()).emailVerified()).isFalse();
    }

    @Test void expiryAndChangeInvalidateTheChallenge() {
        var mail=ids.issue(u.getId());
        db.update("update identity_accounts set pin_until=1 where uid=?",u.getId());
        assertThatThrownBy(()->ids.verify(u.getId(),mail.code())).isInstanceOf(ApiException.class);
        profiles.updateProfile(u.getId(),new UpdateProfileRequest(u.getLogin(),"new@example.org"));
        assertThatThrownBy(()->ids.verify(u.getId(),mail.code())).isInstanceOf(ApiException.class);
        assertThat(ids.state(u.getId()).emailVerified()).isFalse();
    }

    @Test void guessingAndSpammingAreLimited() {
        var mail=ids.issue(u.getId());
        for (int n=0;n<5;n++) assertThatThrownBy(()->ids.verify(u.getId(), "000000".equals(mail.code())?"111111":"000000")).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->ids.verify(u.getId(),mail.code())).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->ids.issue(u.getId())).isInstanceOf(ApiException.class);
        assertThat(CodeDelivery.valid("one@example.org,two@example.org")).isFalse();
        assertThatThrownBy(()->new CodeDelivery().claim("invalid")).isInstanceOf(ApiException.class);
    }

    @Test void noImplicitLinkOrAccountSwitch() {
        var account=new GoogleIdentity.Account("123",u.getEmail(),true);
        assertThatThrownBy(()->ids.signIn(account)).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->ids.link(u.getId(),new GoogleIdentity.Account("456","wrong@example.org",true))).isInstanceOf(ApiException.class);
        assertThat(ids.link(u.getId(),account).googleLinked()).isTrue();
        assertThat(ids.signIn(account).user().id()).isEqualTo(u.getId());
        assertThatThrownBy(()->profiles.updateProfile(u.getId(),new UpdateProfileRequest(u.getLogin(),"new@example.org"))).isInstanceOf(ApiException.class);
    }

    @Test void mobilePasswordRequiresTheOriginalIdentityAndCannotResetAnExistingPassword() {
        var google = new GoogleIdentity.Account("original","player@gmail.com",true);
        var id = ids.signIn(google).user().id();
        var other = new GoogleIdentity.Account("other","player@gmail.com",true);
        var password = UUID.randomUUID().toString();
        assertThatThrownBy(()->ids.setFirstPassword(id,other,password,password)).isInstanceOf(ApiException.class);
        assertThat(ids.setFirstPassword(id,google,password,password).googleOnly()).isFalse();
        assertThatThrownBy(()->ids.setFirstPassword(id,google,password,password)).isInstanceOf(ApiException.class);
    }

    @Test void googleRegistrationAndSuspension() {
        var acct=new GoogleIdentity.Account("456","test@gmail.com",true);
        var id=ids.signIn(acct).user().id();
        assertThat(ids.state(id).googleOnly()).isTrue();
        assertThat(ids.signIn(acct).user().id()).isEqualTo(id);
        db.update("insert into community_accounts(uid,suspended) values(?,true)",id);
        assertThatThrownBy(()->ids.signIn(acct)).isInstanceOf(ApiException.class);
    }

    @Test void googleSignatureAudienceAndOneTimeNonce() {
        var pair=Jwts.SIG.RS256.keyPair().build();
        var g=spy(new GoogleIdentity(json));
        doReturn((RSAPublicKey)pair.getPublic()).when(g).key("test-key");
        var controller=new IdentityController(ids,g,new CodeDelivery());
        var challenge=controller.challenge(null).get("nonce");
        var token=Jwts.builder().header().keyId("test-key").and().subject("1234").issuer("https://accounts.google.com")
            .audience().add("test").and().claim("email_verified",true).claim("email","signed@gmail.com").claim("nonce",challenge)
            .expiration(new Date(System.currentTimeMillis()+120000)).signWith(pair.getPrivate(),Jwts.SIG.RS256).compact();
        assertThatThrownBy(()->g.verify(token,"wrong",challenge)).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->g.verify(token,"test","other")).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->g.verify(token.substring(0,token.length()-5)+"abcde","test",challenge)).isInstanceOf(ApiException.class);
        var proof=new IdentityController.Proof(challenge,token);
        assertThat(controller.login(proof).user().email()).isEqualTo("signed@gmail.com");
        assertThatThrownBy(()->controller.login(proof)).isInstanceOf(ApiException.class);
    }
}
