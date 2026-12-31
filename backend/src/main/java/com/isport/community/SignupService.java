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
    private record Draft(String login, String email, String passwordHash) {}
    private final JdbcTemplate db;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final Identities identities;
    private final TransactionTemplate transactions;
    private final CodeDelivery delivery;
    private final SecureRandom random = new SecureRandom();

    SignupService(CommunityStore store, UserRepository users, PasswordEncoder encoder,
                  Identities identities, TransactionTemplate transactions, CodeDelivery delivery) {
        this.db = store.sql;
        this.users = users;
        this.encoder = encoder;
        this.identities = identities;
        this.transactions = transactions;
        this.delivery = delivery;
    }

    public boolean requiresCode() {
        // Once enabled, a broken relay must fail closed, never create an unverified user.
        return identities.config().relay() != null;
    }

    private void available(String login, String email) {
        if (users.existsByEmail(email)) throw new ApiException(CONFLICT,"Cet email est déjà utilisé");
        if (users.existsByLogin(login)) throw new ApiException(CONFLICT,"Ce nom d'utilisateur est déjà utilisé");
    }

    public Challenge begin(RegisterRequest request) {
        String relay = identities.config().relay();
        if (!CodeDelivery.supported(relay)) throw CodeDelivery.unavailable();
        String login = request.login().strip();
        String email = request.email().strip().toLowerCase(Locale.ROOT);
        if (!CodeDelivery.valid(email)) throw new ApiException(BAD_REQUEST,"Vérifie ton adresse e-mail.");
        if (!request.password().equals(request.confirmPassword()) ||
                request.password().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ApiException(BAD_REQUEST,"Vérifie ton mot de passe et sa confirmation (72 octets maximum).");
        available(login,email);
        String challenge = CodeDelivery.randomKey();
        String pin = String.format(Locale.ROOT,"%06d",random.nextInt(1000000));
        String passwordHash = encoder.encode(request.password());
        transactions.executeWithoutResult(tx -> {
            long now = System.currentTimeMillis();
            db.queryForObject("select slot from identity_config where slot=1 for update",Integer.class);
            db.update("delete from identity_mail_limits where last_sent<?",now-86400000L);
            identities.charge("global",80,0,now);
            identities.charge("address:"+identities.digest(email),6,60000,now);
            db.update("delete from signup_requests where expires_at<=? or email=?",now,email);
            db.update("""
                insert into signup_requests(challenge,login,email,password_hash,pin_hash,expires_at)
                values (?,?,?,?,?,?)
                """,challenge,login,email,passwordHash,identities.digest("signup:"+challenge+":"+pin),now+600000);
        });
        // No transaction or database lock is held while the provider calls back.
        try {
            delivery.send(relay,email,pin);
        } catch (RuntimeException e) {
            db.update("delete from signup_requests where challenge=?",challenge);
            throw e;
        }
        return new Challenge(challenge,600,60);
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
        available(draft.login(),draft.email());
        User user = users.saveAndFlush(new User(draft.login(), draft.email(), draft.passwordHash()));
        db.update("insert into identity_accounts(uid,verified_email) values (?,?)",user.getId(),draft.email());
        return UserResponse.from(user);
    }

    private ApiException invalid() {
        return new ApiException(BAD_REQUEST,"Code incorrect ou expiré. Demande un nouveau code après cinq essais.");
    }
}
