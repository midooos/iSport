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
public class VenueController {
    private final CommunityStore db;
    private final Community c;
    public VenueController(CommunityStore db,Community c) { this.db=db; this.c=c; }

    @GetMapping("/venues")
    public Object venues(@AuthenticationPrincipal Long uid) {
        var time=now().withSecond(0).withNano(0);
        var day=time.toLocalDate();
        var places=db.rows("""
            select v.id,v.owner_id,v.name,v.location,v.sport,v.price,v.status,v.offer,v.discount,v.until_day as "untilDay",
            v.image is not null as photo,
            (select max(o.until_day) from community_orders o where o.venue=v.id and o.product='Visibilité'
                and o.status='confirmed' and o.until_day>=?) as "boostUntil"
            from community_venues v where (v.status='active' or v.owner_id=?) and
            not exists(select 1 from community_accounts a where a.uid=v.owner_id and a.suspended)
            order by "boostUntil" desc nulls last,v.id desc
            """,day,uid);
        var slots=db.rows("""
            select s.venue,s.id,s.start_at,s.end_at,s.price,s.closed,s.booked_by,s.paid,s.play_id,u.login from community_slots s
            join community_venues v on v.id=s.venue left join users u on u.id=s.booked_by
            where v.owner_id=? or s.booked_by=? or (v.status='active' and s.end_at>? and not s.closed)
            order by s.start_at
            """,uid,uid,time);
        Map<Object,List<Map<String,Object>>> byVenue=new HashMap<>();
        for(var s:slots) byVenue.computeIfAbsent(s.remove("venue"),key->new ArrayList<>()).add(s);
        for(var v:places){
            boolean own=uid.equals(v.remove("owner_id"));
            v.put("own",own);
            var list=byVenue.getOrDefault(v.get("id"),List.of());
            for(var s:list){
                Object player=s.remove("booked_by");
                s.put("viaPlay",s.remove("play_id")!=null);
                boolean mine=uid.equals(player);
                s.put("mine",mine);
                s.put("reserved",player!=null);
                s.put("start",s.remove("start_at").toString());
                s.put("end",s.remove("end_at").toString());
                if(!own) s.remove("login");
                if(!own && !mine) s.remove("paid");
            }
            v.put("slots",list);
        }
        return Map.of("places",places,"now",time.toString(),"day",day,"orders",db.rows("""
            select o.id,o.venue,o.product,o.label,o.amount,o.status,o.until_day as "untilDay",cast(o.created_at as date) as "day"
            from community_orders o join community_venues v on v.id=o.venue where v.owner_id=? order by o.id desc
            """,uid),"sponsors",db.rows("""
            select o.id,o.label,v.name from community_orders o join community_venues v on v.id=o.venue
            where o.status='confirmed' and o.product in ('Tournoi','Publicité') and o.until_day>=? and v.status='active'
            and not exists(select 1 from community_accounts a where a.uid=v.owner_id and a.suspended) order by o.id desc
            """,day));
    }

    private Map<String,Object> owner(long uid,long id,boolean active) {
        var v=db.one("select id,owner_id,status,price,discount,until_day from community_venues where id=? for update",id);
        allow(v.get("owner_id").equals(uid) && (!active || "active".equals(v.get("status"))));
        return v;
    }
    @PostMapping("/venues")
    public Object submit(@AuthenticationPrincipal Long uid,@RequestBody Map<String,Object> b) {
        db.lockUser(uid);
        check(db.count("select count(*) from community_venues where owner_id=? and status='pending'",uid)<5,
            "Tu as déjà cinq terrains en attente.");
        long venue=db.insert("insert into community_venues(owner_id,name,location,sport,price) values(?,?,?,?,?)",
            uid,field(b,"name",2,100),field(b,"location",2,200),field(b,"sport",2,60),number(b,"price",1,5000));
        c.admins("Un terrain attend ta validation.");
        return Map.of("id",venue);
    }
    @PutMapping("/venues")
    public Object update(@AuthenticationPrincipal Long uid,@RequestBody Map<String,Object> b) {
        long key=id(b);
        owner(uid,key,true);
        int discount=number(b,"discount",0,90);
        LocalDate until=null;
        String offer=field(b,"offer",discount>0?1:0,80);
        if(discount>0){
            try { until=LocalDate.parse(field(b,"untilDay",10,10)); }
            catch(java.time.format.DateTimeParseException ex){throw new ApiException(BAD_REQUEST,"Date invalide.");}
            require(!until.isBefore(now().toLocalDate()),"L’offre doit être valable aujourd’hui ou plus tard.");
        }
        db.sql.update("update community_venues set price=?,discount=?,offer=?,until_day=? where id=?",
            number(b,"price",1,5000),discount,offer,until,key);
        return Map.of("ok",true);
    }
    @PutMapping("/venues/{key}/photo")
    public Object photo(@AuthenticationPrincipal Long uid,@PathVariable long key,
                        @RequestParam("photo") org.springframework.web.multipart.MultipartFile photo) {
        owner(uid,key,false);
        var bytes=com.isport.service.ProfileImage.normalize(photo);
        db.sql.update("update community_venues set image=? where id=?",bytes,key);
        return Map.of("ok",true);
    }
    @GetMapping(value="/venues/{key}/photo",produces="image/png")
    public byte[] photo(@AuthenticationPrincipal Long uid,@PathVariable long key) {
        var photo=db.one("""
            select image from community_venues v where id=? and image is not null and
            (owner_id=? or (status='active' and not exists(select 1 from community_accounts a where a.uid=v.owner_id and a.suspended)))
            """,key,uid);
        return (byte[])photo.get("image");
    }
    @PostMapping("/slots")
    public Object slot(@AuthenticationPrincipal Long uid,@RequestBody Map<String,Object> b) {
        long vid=id(b);
        var v=owner(uid,vid,true);
        LocalDateTime start;
        try { start=LocalDateTime.parse(field(b,"start",16,19)); }
        catch(java.time.format.DateTimeParseException ex){throw new ApiException(BAD_REQUEST,"Horaire invalide.");}
        require(start.isAfter(now()) && start.isBefore(now().plusYears(1)) && start.getSecond()==0,"Choisis un créneau à venir cette année.");
        var end=start.plusMinutes(number(b,"minutes",30,240));
        check(!db.exists("community_slots where venue=? and not closed and start_at<? and end_at>?",vid,end,start),
            "Ce créneau chevauche un autre horaire.");
        int price=(int)v.get("price");
        if(v.get("until_day") instanceof LocalDate d && !start.toLocalDate().isAfter(d))
            price=Math.max(1, Math.round(price*(100-(int)v.get("discount"))/100f));
        long sid=db.insert("insert into community_slots(venue,start_at,end_at,price) values(?,?,?,?)",vid,start,end,price);
        return Map.of("id",sid);
    }

    @PutMapping("/slots")
    public Object reserve(@AuthenticationPrincipal Long uid,@RequestBody Map<String,Object> b) {
        long sid=id(b);
        var s=db.one("select * from community_slots where id=? for update",sid);
        var v=db.one("select name,status,owner_id from community_venues where id=? for update",s.get("venue"));
        long owner=(long)v.get("owner_id");
        var user=(Long)s.get("booked_by");
        String action=field(b,"action",3,8);
        boolean future=((LocalDateTime)s.get("start_at")).isAfter(now());
        String detail=v.get("name")+" · "+s.get("start_at").toString().replace("T"," ");
        check(!(boolean)s.get("closed") && !(boolean)s.get("paid"),"Cette opération n’est plus disponible.");
        switch(action) {
            case "book" -> {
                allow(uid!=owner && "active".equals(v.get("status")) && !db.suspended(owner) && !db.blocked(owner,uid));
                check(future && user==null,"Ce créneau n’est plus disponible.");
                db.sql.update("update community_slots set booked_by=? where id=?",uid,sid);
                c.notice(owner,"BOOKING","Nouvelle réservation · "+detail,null);
                c.notice(uid,"BOOKING","Réservation confirmée · "+detail,null);
            }
            case "cancel" -> {
                allow(uid==owner || uid.equals(user));
                check(future && user!=null,"Impossible d’annuler ce créneau.");
                if(s.get("play_id")!=null)
                    for(long member:db.sql.queryForList("select uid from play_parties where game=? and uid<>?",Long.class,s.get("play_id"),user))
                        if(c.settings(member).updates()) c.notice(member,"BOOKING","Réservation annulée · "+detail,null);
                db.sql.update("update community_slots set booked_by=null,play_id=null where id=?",sid);
                c.notice(uid==owner?user:owner,"BOOKING","Réservation annulée · "+detail,null);
            }
            case "close" -> {
                allow(uid==owner);
                check(future && user==null,"Ce créneau est déjà réservé ou passé.");
                db.sql.update("update community_slots set closed=true where id=?",sid);
            }
            case "pay" -> {
                allow(uid==owner);
                check(user!=null,"Aucune réservation.");
                db.sql.update("update community_slots set paid=true where id=?",sid);
                c.notice(user,"BOOKING","Règlement déclaré par le club · "+detail,null);
            }
            default -> throw new ApiException(BAD_REQUEST,"Action inconnue.");
        }
        return Map.of("ok",true);
    }
    @PostMapping("/orders")
    public Object request(@AuthenticationPrincipal Long uid,@RequestBody Map<String,Object> b){
        long vid=id(b);
        owner(uid,vid,true);
        String product=field(b,"product",3,20);
        int price=switch(product){
            case "Pro" -> 39;
            case "Visibilité" -> 20;
            case "Publicité" -> 0;
            case "Tournoi" -> 50;
            default -> throw new ApiException(BAD_REQUEST,"Offre inconnue.");
        };
        String label=field(b,"label",price==0||price==50?4:0,100);
        check(!db.exists("community_orders where venue=? and product=? and (status='pending' or (status='confirmed' and until_day>=?))",
            vid,product,now().toLocalDate()),"Cette offre est déjà active ou en attente.");
        long order=db.insert("insert into community_orders(venue,product,label,amount,created_at) values(?,?,?,?,?)",
            vid,product,label,price,now());
        c.admins("Nouvelle demande d’offre · "+product);
        return Map.of("id",order);
    }
}
