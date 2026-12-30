package com.isport.community;

import com.isport.exception.ApiException;
import static org.springframework.http.HttpStatus.*;
import static com.isport.community.CommunityStore.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.*;

import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.isport.dto.EventNotificationResponse;
import com.isport.entity.Event;
import com.isport.entity.EventMessage;
import com.isport.entity.User;

@Service
public class Community {
    static final long OFFSET=1_000_000_000_000L;
    final CommunityStore db;
    final LiveHub live;
    private final ObjectMapper json;
    public Community(CommunityStore db, LiveHub live, ObjectMapper json) {
        this.db=db;
        this.live=live;
        this.json=json;
    }
    public record Settings(String city,String sport,String level,String bio,List<Integer> days,String hour,
                           boolean visible,boolean showAttendance,boolean matches,boolean messages,
                           boolean updates,boolean social) {
        static final Settings DEFAULT=new Settings("","","Loisir","",List.of(),"18:00",false,false,false,true,true,true);
        boolean accepts(Event e) {
            return matches && !city.isBlank() && e.getPlace().toLowerCase(Locale.ROOT).contains(city.toLowerCase(Locale.ROOT))
                && (sport.isEmpty() || Event.toSportKey(sport).equals(Event.toSportKey(e.getSport())))
                && (days.isEmpty() || days.contains(e.getStartsAt().getDayOfWeek().getValue()%7))
                && !e.getStartsAt().toLocalTime().isBefore(LocalTime.parse(hour));
        }
    }
    Settings parse(Object value) {
        if(value==null) return Settings.DEFAULT;
        try { return json.readValue(value.toString(),Settings.class); }
        catch(JsonProcessingException e) { throw new IllegalStateException("Préférences illisibles",e); }
    }
    public Settings settings(long uid) {
        return parse(db.sql.query("select settings from community_accounts where uid=?",rs->rs.next()?rs.getString(1):null,uid));
    }
    void account(long uid) {
        db.lockUser(uid);
        if(!db.exists("community_accounts where uid=?",uid))
            db.sql.update("insert into community_accounts(uid) values(?)",uid);
    }
    Settings save(long uid,Settings value) {
        require(value.city()!=null && value.sport()!=null && value.bio()!=null && value.level()!=null
            && value.city().length()<=55 && value.bio().length()<=180 && value.sport().length()<=60
            && Set.of("Loisir","Débutant","Intermédiaire","Confirmé","Compétition").contains(value.level())
            && value.days()!=null && value.days().size()<=7 && value.days().stream().allMatch(d->d!=null && d>=0 && d<=6)
            && value.hour()!=null && value.hour().matches("([01][0-9]|2[0-3]):[0-5][0-9]")
            && (!value.matches() || !value.city().isBlank()),"Vérifie tes préférences et ta ville.");
        account(uid);
        try { db.sql.update("update community_accounts set settings=? where uid=?",json.writeValueAsString(value),uid); }
        catch(JsonProcessingException e) { throw new IllegalArgumentException(e); }
        live.changed(uid);
        return value;
    }

    public void notice(long uid,String kind,String text,Event event) {
        db.sql.update("insert into community_notices(uid,kind,body,event_id,title,created_at) values(?,?,?,?,?,?)",
            uid,kind,text,event==null?null:event.getId(),event==null?"iSport":event.getTitle(),now());
        live.changed(uid);
    }
    void admins(String text){
        db.sql.queryForList("select uid from community_admin",Long.class).forEach(id->notice(id,"REPORT",text,null));
    }
    public List<EventNotificationResponse> inbox(long uid) {
        return db.sql.query("select * from community_notices where uid=? order by id desc",(rs,n)->
            new EventNotificationResponse(OFFSET+rs.getLong("id"),(Long)rs.getObject("event_id"),rs.getString("title"),
                rs.getString("kind"),rs.getString("body"),rs.getTimestamp("created_at").toLocalDateTime(),rs.getBoolean("seen")),uid);
    }
    public long unread(long uid) { return db.count("select count(*) from community_notices where uid=? and not seen",uid); }
    public boolean communityId(long id) { return id>OFFSET; }
    public EventNotificationResponse read(long uid,long id) {
        if(db.sql.update("update community_notices set seen=true where uid=? and id=?",uid,id-OFFSET)==0)
            throw new ApiException(NOT_FOUND,"Alerte introuvable.");
        return inbox(uid).stream().filter(x->x.id()==id).findFirst().orElseThrow();
    }
    public void readAll(long uid) { db.sql.update("update community_notices set seen=true where uid=? and not seen",uid); }

    public List<EventMessage> filter(long uid,long gid,List<EventMessage> messages) {
        var hidden=new HashSet<>(db.sql.queryForList("""
            select m.id from event_messages m where m.event_id=? and
            (exists (select 1 from community_hidden h where h.message_id=m.id)
            or exists (select 1 from community_links l where l.state='blocked' and
                ((l.uid=? and l.target=m.author_id) or (l.target=? and l.uid=m.author_id))))
            """,Long.class,gid,uid,uid));
        return messages.stream().filter(m->!hidden.contains(m.getId())).toList();
    }
    public void changed(Event e) {
        if(e.getOrganizer()!=null) live.changed(e.getOrganizer().getId());
        e.getParticipants().forEach(p->live.changed(p.getId()));
    }
    public void membership(Event e,Long uid,boolean joined) {
        db.sql.update("delete from community_queue where gid=? and uid=?",e.getId(),uid);
        if(e.getOrganizer()!=null) {
            long owner=e.getOrganizer().getId();
            if(uid!=owner && settings(owner).updates() && !db.blocked(owner,uid))
                notice(owner,"MATCH",joined?"Un joueur a rejoint ta rencontre.":"Un joueur a quitté ta rencontre.",e);
        }
        changed(e);
        if(!joined) promote(e);
    }
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;
    public void promote(Event e) {
        if(!e.getStartsAt().isAfter(LocalDateTime.now())) return;
        var queue=db.sql.queryForList("select uid from community_queue where gid=? order by id",Long.class,e.getId());
        for(Long uid:queue) {
            if(e.getParticipants().size()>=e.getMaxParticipants()) break;
            db.sql.update("delete from community_queue where gid=? and uid=?",e.getId(),uid);
            if(db.suspended(uid) || (e.getOrganizer()!=null && db.blocked(uid,e.getOrganizer().getId()))) continue;
            if(e.getParticipants().stream().noneMatch(p->uid.equals(p.getId()))) {
                e.getParticipants().add(em.getReference(User.class,uid));
                notice(uid,"MATCH","Une place s’est libérée. Ton inscription est confirmée.",e);
                changed(e);
            }
        }
    }
    public void cancelled(Event e) {
        for(Long uid:db.sql.queryForList("select uid from community_queue where gid=?",Long.class,e.getId()))
            notice(uid,"INFO","La rencontre « "+e.getTitle()+" » a été annulée.",null);
        db.sql.update("delete from community_queue where gid=?",e.getId());
        changed(e);
    }
}
