package com.isport.community;

import com.isport.dto.RegisterRequest;
import com.isport.dto.UserResponse;
import com.isport.entity.User;
import com.isport.exception.ApiException;
import com.isport.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import static org.springframework.http.HttpStatus.*;

@Service
public class SignupService {
    public record Confirmation(String challenge, String code) {}
    public record Challenge(String challenge, int expiresIn, int retryIn) {}
    public record LinkProof(String proof, String password) {}
    private record Draft(String login, String email, String passwordHash) {}
    private final JdbcTemplate db;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final Identities identities;
    private final TransactionTemplate transactions;
    private final CodeDelivery delivery;
    private final FirebaseVerification firebase;
    private final SecureRandom random = new SecureRandom();

    SignupService(CommunityStore store, UserRepository users, PasswordEncoder encoder,
                  Identities identities, TransactionTemplate transactions, CodeDelivery delivery,
                  FirebaseVerification firebase) {
        this.db = store.sql;
        this.users = users;
        this.encoder = encoder;
        this.identities = identities;
        this.transactions = transactions;
        this.delivery = delivery;
        this.firebase = firebase;
    }

    public boolean requiresVerification() {
        // Once enabled, a broken relay must fail closed, never create an unverified user.
        var config = identities.config();
        return config.firebaseKey() != null || config.relay() != null;
    }

    private void available(String login, String email) {
        if (users.existsByEmail(email)) throw new ApiException(CONFLICT,"Cet email est déjà utilisé");
        if (users.existsByLogin(login)) throw new ApiException(CONFLICT,"Ce nom d'utilisateur est déjà utilisé");
    }

    public Challenge begin(RegisterRequest request) {
        var config = identities.config();
        String relay = config.relay();
        String key = config.firebaseKey();
        boolean link = key != null;
        if (link ? !FirebaseVerification.configured(key) : !CodeDelivery.supported(relay))
            throw CodeDelivery.unavailable();
        String login = request.login().strip();
        String email = request.email().strip().toLowerCase(Locale.ROOT);
        if (!CodeDelivery.valid(email)) throw new ApiException(BAD_REQUEST,"Vérifie ton adresse e-mail.");
        if (!request.password().equals(request.confirmPassword()) ||
                request.password().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ApiException(BAD_REQUEST,"Vérifie ton mot de passe et sa confirmation (72 octets maximum).");
        available(login,email);
        String proof = CodeDelivery.randomKey();
        // Only a digest of the link is stored. Do not disclose it to the initiating browser.
        String challenge = link ? identities.digest("signup-link:" + proof) : CodeDelivery.randomKey();
        int ttl = link ? 1200 : 600;
        String pin = String.format(Locale.ROOT,"%06d",random.nextInt(1000000));
        String passwordHash = encoder.encode(request.password());
        transactions.executeWithoutResult(tx -> {
            long now = System.currentTimeMillis();
            db.queryForObject("select slot from identity_config where slot=1 for update",Integer.class);
            db.update("delete from identity_mail_limits where last_sent<?",now-86400000L);
            identities.charge("global",link ? 800 : 80,0,now);
            identities.charge("address:"+identities.digest(email),6,60000,now);
            db.update("delete from signup_requests where expires_at<=? or email=?",now,email);
            db.update("""
                insert into signup_requests(challenge,login,email,password_hash,pin_hash,expires_at)
                values (?,?,?,?,?,?)
                """,challenge,login,email,passwordHash,link ? "firebase" : identities.digest("signup:"+challenge+":"+pin),now+ttl*1000L);
        });
        // No transaction or database lock is held while the provider calls back.
        try {
            if (link) firebase.send(key,email,proof);
            else delivery.send(relay,email,pin);
        } catch (RuntimeException e) {
            db.update("delete from signup_requests where challenge=?",challenge);
            throw e;
        }
        return new Challenge(link ? "email-link" : challenge,ttl,60);
    }

    public UserResponse confirm(LinkProof request) {
        String key = identities.config().firebaseKey();
        if (key == null || request.proof() == null || !request.proof().matches("[a-zA-Z0-9_-]{43}")
                || request.password() == null || request.password().isEmpty()
                || request.password().getBytes(StandardCharsets.UTF_8).length > 72) throw expiredLink();
        String id = identities.digest("signup-link:" + request.proof());
        Draft draft = db.query("""
                select login,email,password_hash from signup_requests
                where challenge=? and pin_hash='firebase' and attempts<5 and expires_at>?
                """, (r,i)->new Draft(r.getString(1),r.getString(2),r.getString(3)),
                id,System.currentTimeMillis()).stream().findFirst().orElseThrow(this::expiredLink);
        // Both possession of the mailed link and knowledge of the registration
        // password are required, even if the mailbox was previously verified.
        if (!encoder.matches(request.password(),draft.passwordHash())) {
            db.update("update signup_requests set attempts=attempts+1 where challenge=? and attempts<5",id);
            throw new ApiException(BAD_REQUEST,"Mot de passe incorrect. Après cinq essais, recommence l’inscription.");
        }
        firebase.check(key,draft.email());
        return transactions.execute(tx -> {
            int consumed = db.update("""
                    delete from signup_requests where challenge=? and pin_hash='firebase'
                    and attempts<5 and expires_at>?
                    """,id,System.currentTimeMillis());
            if (consumed!=1) throw expiredLink();
            return create(draft);
        });
    }

    private ApiException expiredLink() {
        return new ApiException(BAD_REQUEST,"Lien invalide, déjà utilisé ou expiré. Recommence l’inscription.");
    }

    @Transactional(noRollbackFor=ApiException.class)
    public UserResponse finish(Confirmation request) {
        String key = request.challenge();
        String code = request.code();
        if (key==null || !key.matches("[a-zA-Z0-9_-]{43}") || code==null || !code.matches("[0-9]{6}")) throw invalid();
        int updated = db.update("""
              update signup_requests set attempts=attempts+1
              where challenge=? and attempts<5 and expires_at>?
              """,key,System.currentTimeMillis());
        if (updated!=1) throw invalid();
        Draft draft = db.query("select login,email,password_hash from signup_requests where challenge=? and pin_hash=?",
                (r,i)->new Draft(r.getString(1),r.getString(2),r.getString(3)),
                key,identities.digest("signup:"+key+":"+code)).stream().findFirst().orElseThrow(this::invalid);
        db.update("delete from signup_requests where challenge=?",key);
        return create(draft);
    }

    private UserResponse create(Draft draft) {
        available(draft.login(),draft.email());
        User user = users.saveAndFlush(new User(draft.login(), draft.email(), draft.passwordHash()));
        db.update("insert into identity_accounts(uid,verified_email) values (?,?)",user.getId(),draft.email());
        return UserResponse.from(user);
    }

    private ApiException invalid() {
        return new ApiException(BAD_REQUEST,"Code incorrect ou expiré. Demande un nouveau code après cinq essais.");
    }
}
