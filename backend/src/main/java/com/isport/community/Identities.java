package com.isport.community;

import com.isport.dto.LoginResponse;
import com.isport.dto.UserResponse;
import com.isport.entity.User;
import com.isport.exception.ApiException;
import com.isport.repository.UserRepository;
import com.isport.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.http.HttpStatus.*;

@Service
public class Identities {
    record Config(String client, String relay, String firebaseKey) {}
    record State(boolean emailVerified, boolean googleLinked, boolean googleOnly) {}
    private static final SecureRandom random = new SecureRandom();
    private final JdbcTemplate db;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService tokens;
    private final CommunityStore store;
    private final SecretKeySpec secret;

    Identities(CommunityStore store, UserRepository users, PasswordEncoder encoder, JwtService tokens,
               @Value("${app.jwt.secret}") String secret) {
        this.db = store.sql;
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.store = store;
        this.secret = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    Config config() {
        return db.query("select google_client,mail_url,firebase_key from identity_config where slot=1",
                (r,i) -> new Config(r.getString(1), r.getString(2), r.getString(3))).stream().findFirst().orElse(new Config(null,null,null));
    }

    State state(long uid) {
        return db.query("""
                select a.verified_email=u.email, a.google_sub is not null, a.google_only
                from identity_accounts a join users u on u.id=a.uid where a.uid=?
                """, (r,i) -> new State(r.getBoolean(1),r.getBoolean(2),r.getBoolean(3)),uid)
                .stream().findFirst().orElse(new State(false,false,false));
    }

    // Caller already holds the user row lock, including when changing the address back.
    public void changingAddress(long uid) {
        if (state(uid).googleLinked()) throw new ApiException(CONFLICT, "L’adresse est liée à Google.");
        db.update("update identity_accounts set verified_email=null,pin_hash=null,pin_until=null where uid=?",uid);
    }

    private User locked(long uid) {
        return users.findByIdForUpdate(uid).orElseThrow(() -> new ApiException(UNAUTHORIZED, "Session expirée."));
    }

    private void ensure(long uid) {
        if (db.queryForObject("select count(*) from identity_accounts where uid=?",Integer.class,uid)==0)
            db.update("insert into identity_accounts(uid) values (?)",uid);
    }

    private LoginResponse session(User user) {
        if (store.suspended(user.getId())) throw new ApiException(FORBIDDEN,"Ce compte est suspendu.");
        return new LoginResponse(tokens.generateToken(user.getId()), UserResponse.from(user));
    }

    @Transactional
    LoginResponse signIn(GoogleIdentity.Account google) {
        var existing = db.query("select uid from identity_accounts where google_sub=?",
                (rs,i) -> rs.getLong(1), google.sub());
        if (!existing.isEmpty()) {
            User user = locked(existing.get(0));
            if (!user.getEmail().equals(google.email()))
                throw new ApiException(CONFLICT,"L’adresse Google a changé. Contacte le support.");
            return session(user);
        }
        if (users.existsByEmail(google.email()) || !google.authoritative())
            throw new ApiException(CONFLICT,"Passe par ton adresse et ton mot de passe, puis lie Google dans Profil → Compte et sécurité.");
        String login = "joueur-" + UUID.randomUUID().toString().substring(0,10);
        User user = users.saveAndFlush(new User(login, google.email(), encoder.encode(CodeDelivery.randomKey())));
        db.update("insert into identity_accounts(uid,verified_email,google_sub,google_only) values (?,?,?,true)",
                user.getId(), google.email(), google.sub());
        return session(user);
    }

    @Transactional
    State link(long uid, GoogleIdentity.Account google) {
        User user = locked(uid);
        State current = state(uid);
        if (!user.getEmail().equals(google.email())) throw new ApiException(CONFLICT,"Choisis le compte Google avec la même adresse que ton profil.");
        if (!google.authoritative() && !current.emailVerified()) throw new ApiException(CONFLICT,"Confirme ton adresse par code avant de lier Google.");
        if (current.googleLinked() || db.queryForObject("select count(*) from identity_accounts where google_sub=?",Integer.class,google.sub())!=0)
            throw new ApiException(CONFLICT,"Ce compte est déjà associé.");
        ensure(uid);
        db.update("update identity_accounts set google_sub=?,verified_email=?,pin_hash=null,pin_until=null where uid=?",
                google.sub(),google.email(),uid);
        return state(uid);
    }

    @Transactional
    State setFirstPassword(long uid, GoogleIdentity.Account google, String password, String confirmation) {
        User user = locked(uid);
        if (password == null || password.isBlank() || password.length() < 8 ||
            password.getBytes(StandardCharsets.UTF_8).length > 72 || !password.equals(confirmation))
            throw new ApiException(BAD_REQUEST,"Vérifie le mot de passe et sa confirmation.");
        if (!user.getEmail().equals(google.email()) ||
            db.update("update identity_accounts set google_only=false where uid=? and google_only and google_sub=?", uid, google.sub())!=1)
            throw new ApiException(FORBIDDEN,"Choisis le compte Google associé à ce profil.");
        user.changePasswordHash(encoder.encode(password));
        return state(uid);
    }

    String digest(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(secret);
            return HexFormat.of().formatHex(mac.doFinal(("isport-email-v1:" + value).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException ex) { throw new IllegalStateException(ex); }
    }

    void charge(String bucket, int max, long interval, long now) {
        var rows = db.query("select last_sent,daily_count from identity_mail_limits where bucket=? for update",
                (r,i) -> new long[]{r.getLong(1),r.getLong(2)},bucket);
        if (rows.isEmpty()) {
            db.update("insert into identity_mail_limits(bucket,last_sent,daily_count) values (?,?,1)",bucket,now);
            return;
        }
        long[] prev = rows.get(0);
        if (now/86400000L!=prev[0]/86400000L) prev[1]=0;
        if (now-prev[0]<interval || prev[1]>=max)
            throw new ApiException(TOO_MANY_REQUESTS,prev[1]>=max ? "Quota atteint. Réessaie demain." : "Attends une minute avant un nouvel envoi.");
        db.update("update identity_mail_limits set last_sent=?,daily_count=? where bucket=?",now,prev[1]+1,bucket);
    }

    @Transactional
    CodeDelivery.Envelope issue(long uid) {
        String email = locked(uid).getEmail();
        if (!CodeDelivery.valid(email)) throw new ApiException(BAD_REQUEST,"Vérifie ton adresse e-mail.");
        if (state(uid).emailVerified()) throw new ApiException(CONFLICT,"Cette adresse est déjà vérifiée.");
        long now = System.currentTimeMillis();
        // One PostgreSQL lock serialises quota allocation, never the external mail request.
        if (db.queryForList("select slot from identity_config where slot=1 for update").isEmpty()) throw CodeDelivery.unavailable();
        db.update("delete from identity_mail_limits where last_sent<?",now-86400000L);
        charge("global",80,0,now);
        charge("user:"+uid,6,60000,now);
        charge("address:"+digest(email),6,60000,now);
        String pin = String.format(Locale.ROOT,"%06d",random.nextInt(1000000));
        ensure(uid);
        db.update("update identity_accounts set pin_hash=?,pin_until=?,tries=0 where uid=?",
                digest(uid+"|"+email+"|"+pin),now+600000L,uid);
        return new CodeDelivery.Envelope(email,pin,now+600000L);
    }

    @Transactional(noRollbackFor=ApiException.class)
    State verify(long uid,String code) {
        String email = locked(uid).getEmail();
        long now = System.currentTimeMillis();
        int active = db.update("update identity_accounts set tries=tries+1 where uid=? and pin_hash is not null and tries<5 and pin_until>?",uid,now);
        if (active==0 || code==null || !code.matches("[0-9]{6}") ||
                db.update("update identity_accounts set verified_email=?,pin_hash=null,pin_until=null where uid=? and pin_hash=?",
                        email,uid,digest(uid+"|"+email+"|"+code))!=1)
            throw new ApiException(BAD_REQUEST,"Code incorrect ou expiré. Demande un nouveau code après cinq essais.");
        return state(uid);
    }
}
