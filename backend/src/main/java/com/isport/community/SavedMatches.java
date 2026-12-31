package com.isport.community;

import com.isport.exception.ApiException;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/saved")
class SavedMatches {
    private final CommunityStore store;
    record Choice(boolean saved) {}

    SavedMatches(CommunityStore store) { this.store = store; }

    @GetMapping
    List<Long> list(@AuthenticationPrincipal Long uid) {
        return store.sql.queryForList("""
                select s.event_id from saved_matches s join events e on e.id=s.event_id
                where s.uid=? and e.cancelled_at is null and e.starts_at>?
                order by e.starts_at
                """,Long.class,uid,LocalDateTime.now());
    }

    @PutMapping("/{event}")
    @Transactional
    List<Long> toggle(@AuthenticationPrincipal Long uid,@PathVariable long event,@RequestBody Choice choice) {
        store.lockUser(uid);
        if (!choice.saved()) {
            store.sql.update("delete from saved_matches where uid=? and event_id=?",uid,event);
        } else {
            if (!store.exists("events where id=? and cancelled_at is null and starts_at>?",event,LocalDateTime.now()))
                throw new ApiException(NOT_FOUND,"Cette rencontre n’est plus disponible.");
            if (!store.exists("saved_matches where uid=? and event_id=?",uid,event))
                store.sql.update("insert into saved_matches(uid,event_id) values (?,?)",uid,event);
        }
        return list(uid);
    }
}
