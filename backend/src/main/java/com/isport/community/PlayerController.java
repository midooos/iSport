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
public class PlayerController {
    private final Community c;
    private final CommunityStore db;
    public PlayerController(Community c,CommunityStore db) {
        this.c=c;
        this.db=db;
    }

    @GetMapping("/access")
    public Map<String,String> access(@AuthenticationPrincipal Long uid) {
        c.account(uid);
        db.sql.update("update community_accounts set seen_at=? where uid=?",now(),uid);
        return Map.of("role",db.admin(uid)?"admin":"player");
    }

    @GetMapping("/settings")
    public Community.Settings settings(@AuthenticationPrincipal Long uid) { return c.settings(uid); }

    @PutMapping("/settings")
    public Community.Settings save(@AuthenticationPrincipal Long uid,@RequestBody Community.Settings prefs) {
        return c.save(uid,prefs);
    }

    @GetMapping("/players/{id}")
    @Transactional(readOnly=true)
    public Map<String,Object> player(@AuthenticationPrincipal Long uid,@PathVariable long id) {
        var prefs=c.settings(id);
        if(db.suspended(id) || (uid!=id && (!prefs.visible() || db.blocked(uid,id))))
            throw new ApiException(NOT_FOUND,"Ce profil n’est pas disponible.");
        var result=db.one("select login from users where id=?",id);
        result.putAll(Map.of("sport",prefs.sport(),"level",prefs.level(),"city",prefs.city(),
            "bio",prefs.bio(),"days",prefs.days(),"hour",prefs.hour()));
        if(prefs.showAttendance()){
            var stats=db.one("select count(*) total,sum(present) attended from community_attendance where uid=?",id);
            if((long)stats.get("total")>0) result.put("attendance",stats);
        }
        return result;
    }

    @GetMapping("/players")
    public List<Map<String,Object>> players(@AuthenticationPrincipal Long uid) {
        var people=db.rows("""
            select u.id,u.login,a.settings,x.state outgoing,y.state incoming,
            p.total,p.attended from users u
            left join community_accounts a on a.uid=u.id
            left join community_links x on x.uid=? and x.target=u.id
            left join community_links y on y.uid=u.id and y.target=?
            left join (select uid,count(*) total,sum(present) attended from community_attendance group by uid) p on p.uid=u.id
            where u.id<>? and (a.suspended is null or not a.suspended)
            and (a.settings is not null or x.state is not null or y.state is not null) order by u.login
            """,uid,uid,uid);
        var result=new ArrayList<Map<String,Object>>();
        for(var p:people){
            var prefs=c.parse(p.remove("settings"));
            var total=p.remove("total");
            var attended=p.remove("attended");
            boolean blocked="blocked".equals(p.get("outgoing"));
            if(!blocked && "blocked".equals(p.get("incoming"))) continue;
            if(!prefs.visible() && p.get("incoming")==null && p.get("outgoing")==null) continue;
            if(!blocked && prefs.visible()){
                p.putAll(Map.of("sport",prefs.sport(),"level",prefs.level(),"city",prefs.city(),
                    "bio",prefs.bio(),"days",prefs.days(),"hour",prefs.hour()));
                if(prefs.showAttendance() && total!=null)
                    p.put("attendance",Map.of("total",total,"attended",attended));
            }
            result.add(p);
        }
        return result;
    }

    @PostMapping("/players")
    public Map<String,Boolean> link(@AuthenticationPrincipal Long uid,@RequestBody Map<String,Object> b){
        long target=id(b);
        require(uid!=target,"Choisis un autre membre.");
        db.lockUser(Math.min(uid,target));
        db.lockUser(Math.max(uid,target));
        String action=field(b,"action",3,10);
        if(action.equals("unblock")){
            db.sql.update("delete from community_links where uid=? and target=? and state='blocked'",uid,target);
        } else if(action.equals("block")){
            remove(uid,target);
            if(!db.exists("community_links where uid=? and target=?",uid,target))
                add(uid,target,"blocked");
        } else {
            allow(!db.blocked(uid,target) && !db.suspended(target));
            var prefs=c.settings(target);
            switch(action) {
                case "remove" -> remove(uid,target);
                case "invite" -> {
                    allow(prefs.visible());
                    check(!db.exists("community_links where (uid=? and target=?) or (uid=? and target=?)",uid,target,target,uid),
                        "Une demande existe déjà.");
                    add(uid,target,"pending");
                    if(prefs.social()) c.notice(target,"SOCIAL","Tu as une nouvelle demande d’ami.",null);
                }
                case "accept" -> {
                    check(db.sql.update("update community_links set state='friend' where uid=? and target=? and state='pending'",target,uid)==1,
                        "Cette demande n’est plus disponible.");
                    add(uid,target,"friend");
                    if(prefs.social()) c.notice(target,"SOCIAL","Ta demande d’ami a été acceptée.",null);
                }
                default -> throw new ApiException(BAD_REQUEST,"Action inconnue.");
            }
        }
        c.live.changed(uid);
        c.live.changed(target);
        return Map.of("ok",true);
    }
    private void add(long a,long b,String state){
        db.sql.update("insert into community_links(uid,target,state) values(?,?,?)",a,b,state);
    }
    private void remove(long a,long b){
        db.sql.update("delete from community_links where state<>'blocked' and ((uid=? and target=?) or (uid=? and target=?))",a,b,b,a);
    }
}
