package com.isport.community;

import com.isport.dto.LoginResponse;
import com.isport.exception.ApiException;
import java.util.*;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
class IdentityController {
    private final Identities accounts;
    private final GoogleIdentity google;
    private final CodeDelivery delivery;
    private final Map<String, Challenge> challenges = new HashMap<>();

    record Options(String googleClientId, boolean emailCodes, boolean emailLinks) {}
    record Proof(String nonce, String credential) {}
    record Challenge(long uid, long until) {}
    record Ticket(String ticket) {}
    record Pin(String code) {}
    record FirstPassword(String nonce, String credential, String password, String confirmation) {}

    IdentityController(Identities accounts, GoogleIdentity google, CodeDelivery delivery) {
        this.accounts = accounts;
        this.google = google;
        this.delivery = delivery;
    }

    @GetMapping("/auth/options")
    Options options() {
        var config = accounts.config();
        return new Options(config.client(), CodeDelivery.supported(config.relay()), config.firebaseKey()!=null);
    }

    @GetMapping("/identity")
    Identities.State status(@AuthenticationPrincipal Long uid) {
        return accounts.state(uid);
    }

    @PostMapping("/identity/email/send")
    Map<String,Integer> send(@AuthenticationPrincipal Long uid) {
        String url = accounts.config().relay();
        if (!CodeDelivery.supported(url)) throw CodeDelivery.unavailable();
        var envelope = accounts.issue(uid);
        delivery.send(url,envelope.email(),envelope.code());
        return Map.of("expiresIn",600, "retryIn",60);
    }

    @PostMapping("/auth/mail/deliver")
    ResponseEntity<CodeDelivery.Envelope> claim(@RequestBody Ticket request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(delivery.claim(request.ticket()));
    }

    @PostMapping("/identity/email/verify")
    Identities.State verify(@AuthenticationPrincipal Long uid,@RequestBody Pin pin) {
        return accounts.verify(uid,pin.code());
    }

    @PostMapping("/auth/google/challenge")
    Map<String,String> challenge(@AuthenticationPrincipal Long uid) {
        if (accounts.config().client()==null) throw new ApiException(SERVICE_UNAVAILABLE,"Google indisponible.");
        long now = System.currentTimeMillis();
        String nonce = CodeDelivery.randomKey();
        synchronized (challenges) {
            challenges.values().removeIf(c -> c.until() < now);
            if (challenges.size()>=5000) throw new ApiException(TOO_MANY_REQUESTS,"Réessaie plus tard.");
            challenges.put(nonce, new Challenge(uid==null?0:uid,now+600000));
        }
        return Map.of("nonce",nonce);
    }

    private GoogleIdentity.Account proof(long uid, Proof proof) {
        Challenge ch;
        synchronized (challenges) { ch = challenges.remove(proof.nonce()); }
        String client = accounts.config().client();
        if (client==null || ch==null || ch.uid()!=uid || ch.until()<System.currentTimeMillis())
            throw new ApiException(UNAUTHORIZED,"Demande Google expirée. Réessaie.");
        return google.verify(proof.credential(),client,proof.nonce());
    }

    @PostMapping("/auth/google")
    LoginResponse login(@RequestBody Proof proof) {
        return accounts.signIn(proof(0,proof));
    }

    @PostMapping("/identity/google/password")
    Identities.State firstPassword(@AuthenticationPrincipal Long uid,@RequestBody FirstPassword input) {
        var account = proof(uid, new Proof(input.nonce(),input.credential()));
        return accounts.setFirstPassword(uid,account,input.password(),input.confirmation());
    }

    @PostMapping("/identity/google")
    Identities.State link(@AuthenticationPrincipal Long uid,@RequestBody Proof proof) {
        return accounts.link(uid, proof(uid,proof));
    }
}
