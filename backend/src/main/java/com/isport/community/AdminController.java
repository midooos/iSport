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
public class AdminController {
    private final CommunityStore db;
    private final Community c;
    private final EventRepository events;
    private final com.isport.service.EventNotificationService alerts;

    public AdminController(CommunityStore db, Community c, EventRepository events, com.isport.service.EventNotificationService alerts){
        this.db=db;
        this.c=c;
        this.events=events;
        this.alerts=alerts;
    }

    // The operator provisions only a SHA-256 digest of a random 256-bit secret, outside Git.
    @PostMapping("/admin/claim")
    public Object claim(@AuthenticationPrincipal Long uid,@RequestBody Map<String,Object> b) throws java.security.NoSuchAlgorithmException {
        String code=field(b,"code",40,80);
        byte[] supplied=java.security.MessageDigest.getInstance("SHA-256")
            .digest(code.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var rows=db.rows("select digest from community_activation where slot=1 for update");
        allow(!rows.isEmpty() && java.security.MessageDigest.isEqual(supplied,
            HexFormat.of().parseHex((String)rows.get(0).get("digest"))) && !db.exists("community_admin"));
        db.sql.update("insert into community_admin(slot,uid) values(1,?)",uid);
        db.sql.update("delete from community_activation where slot=1");
        audit(uid,"activation",uid);
        return Map.of("role","admin");
    }

    @PostMapping("/reports")
    public Object report(@AuthenticationPrincipal Long uid,@RequestBody Map<String,Object> b) {
        String kind=field(b,"kind",4,10),reason=field(b,"reason",5,350);
        long target=id(b);
        db.lockUser(uid);
        check(!db.exists("community_reports where uid=? and kind=? and target=? and status='open'",uid,kind,target),
            "Tu as déjà signalé cet élément.");
        check(db.count("select count(*) from community_reports where uid=? and created_at>?",uid,now().minusHours(1))<12,
            "Trop de signalements. Réessaie plus tard.");
        var item=switch(kind) {
            case "player" -> db.one("select id as subject, login as evidence from users where id=?",target);
            case "event" -> db.one("select organizer_id as subject,title as evidence from events where id=? and cancelled_at is null",target);
            case "venue" -> db.one("select owner_id as subject,name as evidence from community_venues where id=? and status='active'",target);
            case "message" -> db.one("""
                select m.author_id as subject,m.content as evidence from event_messages m join events e on e.id=m.event_id
                where m.id=? and e.cancelled_at is null and (e.organizer_id=? or exists
                (select 1 from event_participants p where p.event_id=e.id and p.user_id=?))
                and not exists (select 1 from community_hidden h where h.message_id=m.id)
                """,target,uid,uid);
            default -> throw new ApiException(BAD_REQUEST,"Signalement inconnu.");
        };
        allow(item.get("subject")!=null && !uid.equals(item.get("subject")));
        long key=db.insert("insert into community_reports(uid,kind,target,subject,reason,evidence,created_at) values(?,?,?,?,?,?,?)",
            uid,kind,target,item.get("subject"),reason,item.get("evidence"),now());
        c.admins("Nouveau signalement à examiner.");
        return Map.of("id",key);
    }

    @GetMapping("/admin")
    public Object panel(@AuthenticationPrincipal Long uid) {
        allow(db.admin(uid));
        return Map.of("metrics",Map.of(
            "active",db.count("select count(*) from community_accounts where seen_at>? and not suspended",now().minusDays(7)),
            "games",db.count("select count(*) from events where cancelled_at is null and starts_at>?",LocalDateTime.now()),
            "bookings",db.count("select count(*) from community_slots where booked_by is not null"),
            "recorded",db.count("select coalesce(sum(amount),0) from community_orders where status='confirmed'")),
            "people",db.rows("""
                select u.id,u.login,coalesce(a.suspended,false) as suspended,
                case when u.id=? then 'admin' else 'player' end as "role" from users u
                left join community_accounts a on u.id=a.uid order by u.login
                """,uid),
            "reports",db.rows("""
                select r.id,r.kind,r.target,r.subject,r.reason,r.evidence,r.status,r.created_at as "day",
                a.login as reporter,b.login as "subjectName" from community_reports r
                join users a on a.id=r.uid join users b on b.id=r.subject order by r.id desc
                """),
            "venues",db.rows("""
                select v.id,v.name,v.status,v.location,v.price,v.sport,u.login from community_venues v
                join users u on u.id=v.owner_id order by v.id desc
                """),
            "orders",db.rows("""
                select o.id,o.product,o.label,o.amount,o.status,cast(o.created_at as date) as "day",v.name
                from community_orders o join community_venues v on v.id=o.venue order by o.id desc
                """),
            "logs",db.rows("""
                select a.id,u.login,a.action,a.detail,a.created_at as "at" from community_audit a
                join users u on u.id=a.uid order by a.id desc limit 150
                """));
    }

    private void audit(Long uid,String action,long id) {
        db.sql.update("insert into community_audit(uid,action,detail,created_at) values(?,?,?,?)",uid,action,Long.toString(id),now());
    }
    @PostMapping("/admin")
    public Object decide(@AuthenticationPrincipal Long uid,@RequestBody Map<String,Object> b) {
        allow(db.admin(uid));
        String kind=field(b,"kind",4,8),action=field(b,"action",4,10);
        long key=id(b);
        switch(kind) {
            case "user" -> {
                allow(uid!=key && !db.admin(key));
                require(Set.of("suspend","restore").contains(action),"Décision invalide.");
                c.account(key);
                db.sql.update("update community_accounts set suspended=? where uid=?",action.equals("suspend"),key);
                c.live.changed(key);
            }
            case "venue" -> {
                require(Set.of("active","rejected").contains(action),"Décision invalide.");
                var v=db.one("select owner_id,name from community_venues where id=? for update",key);
                if(action.equals("rejected")) check(!db.exists("community_slots where venue=? and booked_by is not null and end_at>?",key,now()),
                    "Des réservations sont encore en cours. Traite-les avant la suspension.");
                db.sql.update("update community_venues set status=? where id=?",action,key);
                c.notice((long)v.get("owner_id"),"BOOKING",v.get("name")+(action.equals("active")?" est validé.":" est indisponible."),null);
            }
            case "order" -> {
                require(Set.of("confirmed","rejected").contains(action),"Décision invalide.");
                var o=db.one("select * from community_orders where id=? for update",key);
                var v=db.one("select owner_id,status from community_venues where id=? for update",o.get("venue"));
                check(o.get("status").equals("pending"),"Offre déjà traitée.");
                int amount=(int)o.get("amount");
                LocalDate until=null;
                if(action.equals("confirmed")){
                    check(v.get("status").equals("active"),"Valide d’abord le terrain.");
                    if(amount==0) amount=number(b,"amount",1,100000);
                    int duration=switch(o.get("product").toString()){ case "Pro" -> 30; case "Tournoi" -> 1; default -> 7; };
                    until=now().toLocalDate().plusDays(duration-1);
                }
                db.sql.update("update community_orders set status=?,amount=?,until_day=? where id=?",action,amount,until,key);
                c.notice((long)v.get("owner_id"),"BOOKING",o.get("product")+
                    (until==null?" · demande refusée.":" · offre activée en simulation, sans prélèvement."),null);
            }
            case "report" -> moderate(key,action);
            default -> throw new ApiException(BAD_REQUEST,"Décision invalide.");
        }
        audit(uid,kind+" · "+action,key);
        return Map.of("ok",true);
    }
    private void moderate(long id,String action) {
        require(Set.of("resolve","dismiss","hide").contains(action),"Décision invalide.");
        var r=db.one("select * from community_reports where id=? for update",id);
        check("open".equals(r.get("status")),"Signalement déjà traité.");
        if(action.equals("hide")){
            long target=(long)r.get("target");
            if("message".equals(r.get("kind"))){
                long gid=(long)db.one("select event_id from event_messages where id=? for update",target).get("event_id");
                if(!db.exists("community_hidden where message_id=?",target))
                    db.sql.update("insert into community_hidden(message_id) values(?)",target);
                events.findById(gid).ifPresent(c::changed);
            } else {
                allow("event".equals(r.get("kind")));
                Event e=events.findByIdForUpdate(target).orElseThrow(()->new ApiException(NOT_FOUND,"Rencontre déjà retirée."));
                e.cancel();
                c.cancelled(e);
                alerts.notifyParticipants(e,com.isport.entity.EventNotificationType.CANCELLED,"Rencontre retirée par la modération.");
            }
            c.notice((long)r.get("subject"),"INFO","La modération a retiré un de tes contenus.",null);
        }
        db.sql.update("update community_reports set status=? where id=?",action,id);
        c.notice((long)r.get("uid"),"INFO","Ton signalement a été examiné.",null);
    }
}
