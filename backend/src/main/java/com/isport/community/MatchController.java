package com.isport.community;

import com.isport.exception.ApiException;
import static org.springframework.http.HttpStatus.*;
import static com.isport.community.CommunityStore.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.*;

import com.isport.entity.Event;
import com.isport.repository.EventRepository;

@RestController
@RequestMapping("/api")
@Transactional
public class MatchController {
    private final Community c;
    private final CommunityStore db;
    private final EventRepository events;
    public MatchController(Community c,CommunityStore db,EventRepository events) {
        this.c=c;
        this.db=db;
        this.events=events;
    }
    private Event locked(long id) {
        return events.findByIdForUpdate(id).orElseThrow(()->new ApiException(NOT_FOUND,"Rencontre introuvable."));
    }
    private boolean member(Event e,long uid) {
        return e.getParticipants().stream().anyMatch(p->p.getId()==uid);
    }
    private boolean owner(Event e,long uid) {
        return e.getOrganizer()!=null && e.getOrganizer().getId()==uid;
    }
    private void future(Event e) {
        check(e.getStartsAt().isAfter(LocalDateTime.now()),"La rencontre a commencé.");
    }
    @GetMapping("/matches")
    public Map<String,Object> flags(@AuthenticationPrincipal Long uid) {
        return Map.of("urgent",db.sql.queryForList("""
            select c.gid from community_calls c join events e on e.id=c.gid
            where e.cancelled_at is null and e.starts_at>? and c.called_at>?
            and (select count(*) from event_participants p where p.event_id=e.id)<e.max_participants
            """,Long.class,LocalDateTime.now(),now().minusHours(24)),
            "waiting",db.sql.queryForList("select gid from community_queue where uid=?",Long.class,uid));
    }
    @PostMapping("/events/{gid}/wait")
    public Object waitList(@AuthenticationPrincipal Long uid,@PathVariable long gid) {
        Event e=locked(gid);
        future(e);
        boolean waiting=db.sql.update("delete from community_queue where gid=? and uid=?",gid,uid)==0;
        if(waiting){
            allow(e.getOrganizer()==null || !db.blocked(uid,e.getOrganizer().getId()));
            check(!member(e,uid) && e.getParticipants().size()>=e.getMaxParticipants(),"Vérifie les places disponibles.");
            db.sql.update("insert into community_queue(uid,gid) values(?,?)",uid,gid);
        }
        return Map.of("waiting",waiting);
    }
    @PostMapping("/events/{gid}/urgent")
    public Object urgent(@AuthenticationPrincipal Long uid,@PathVariable long gid) {
        Event e=locked(gid);
        allow(owner(e,uid));
        future(e);
        check(e.getParticipants().size()<e.getMaxParticipants(),"Cette rencontre est complète.");
        check(!db.exists("community_calls where gid=? and called_at>?",gid,now().minusMinutes(15)),
            "Une recherche a déjà été lancée récemment.");
        db.sql.update("delete from community_calls where gid=?",gid);
        db.sql.update("insert into community_calls(gid,called_at) values(?,?)",gid,now());
        int count=0;
        for(var a:db.rows("select uid,settings from community_accounts where settings is not null and not suspended and uid<>?",uid)){
            long target=(long)a.get("uid");
            if(!c.parse(a.get("settings")).accepts(e) || member(e,target) || db.blocked(uid,target)) continue;
            c.notice(target,"MATCH","Il reste une place près de toi. Consulte la rencontre pour t’inscrire.",e);
            count++;
        }
        c.changed(e);
        return Map.of("count",count);
    }
    @PostMapping("/events/{gid}/invite")
    public Object invite(@AuthenticationPrincipal Long uid,@PathVariable long gid,@RequestBody Map<String,Object> b) {
        Event e=locked(gid);
        future(e);
        long target=id(b);
        allow((owner(e,uid)||member(e,uid)) && db.exists("community_links where uid=? and target=? and state='friend'",uid,target)
              && !db.suspended(target) && (e.getOrganizer()==null || !db.blocked(target,e.getOrganizer().getId())));
        check(!member(e,target) && !owner(e,target) && c.settings(target).social(),"Invitation indisponible.");
        check(!db.exists("community_notices where uid=? and event_id=? and kind='SOCIAL' and created_at>?",target,gid,now().minusHours(1)),
            "Une invitation a déjà été envoyée.");
        c.notice(target,"SOCIAL","Un ami t’invite à cette rencontre.",e);
        return Map.of("ok",true);
    }
    @GetMapping("/events/{gid}/attendance")
    public Object attendance(@AuthenticationPrincipal Long uid,@PathVariable long gid) {
        return db.rows("""
            select a.uid,a.present from community_attendance a join events e on e.id=a.gid
            where a.gid=? and e.cancelled_at is null and (a.uid=? or e.organizer_id=?)
            """,gid,uid,uid);
    }
    @PostMapping("/events/{gid}/attendance")
    public Object mark(@AuthenticationPrincipal Long uid,@PathVariable long gid,@RequestBody Map<String,Object> b) {
        Event e=locked(gid);
        long target=id(b);
        allow(owner(e,uid) && uid!=target && member(e,target));
        check(!e.getStartsAt().isAfter(LocalDateTime.now()),"La rencontre n’a pas encore commencé.");
        int value=number(b,"present",0,1);
        db.sql.update("delete from community_attendance where gid=? and uid=?",gid,target);
        db.sql.update("insert into community_attendance(gid,uid,present) values(?,?,?)",gid,target,value);
        c.live.changed(target);
        return Map.of("present",value);
    }
}
