package com.isport.community;

import static com.isport.community.CommunityStore.*;
import java.text.Normalizer;
import java.time.*;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** One representative commits their entire party. A full roster alone never books a pitch. */
@RestController
@RequestMapping("/api/play")
@Transactional
public class PlayController {
    private final CommunityStore db;
    private final Community community;
    private final VenueController venues;
    public PlayController(CommunityStore db, Community community, VenueController venues) {
        this.db = db;
        this.community = community;
        this.venues = venues;
    }

    private static final Set<String> SPORTS = Set.of("Football","Padel","Basketball","Tennis","Volley-ball");
    private static String fold(String s) {
        return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").strip().toLowerCase(Locale.ROOT);
    }
    private static final String OPEN_SLOTS = """
        select s.id,s.price,s.start_at,s.end_at,v.name,v.location,v.sport,v.owner_id
        from community_slots s join community_venues v on v.id=s.venue
        where v.status='active' and s.booked_by is null and not s.closed and not s.paid
        and not exists(select 1 from community_accounts a where a.uid=v.owner_id and a.suspended)
        """;

    // For each reachable team size retain one allocation of intact groups.
    // Rebalancing on arrival avoids stranding the last three in 2 + 2 + 3 + 3.
    static List<List<Integer>> teams(List<Integer> sizes,int half) {
        return arrange(sizes,half,-1,null);
    }

    private static List<List<Integer>> arrange(List<Integer> sizes,int half,int mine,Map<String,Object> summary) {
        int[] mask=new int[half+1];
        Arrays.fill(mask,-1);
        mask[0]=0;
        int sum=0;
        for(int i=0;i<sizes.size();i++){
            int n=sizes.get(i);
            sum+=n;
            if(sum>2*half) return List.of();
            for(int j=half;j>=n;j--)
                if(mask[j]==-1 && mask[j-n]!=-1) mask[j]=mask[j-n] | (1<<i);
        }
        for(int j=(sum+1)/2;j<=half;j++) if(mask[j]!=-1){
            var sides=List.<List<Integer>>of(new ArrayList<>(),new ArrayList<>());
            for(int i=0;i<sizes.size();i++) sides.get((mask[j] & (1<<i))==0 ? 1 : 0).add(sizes.get(i));
            if(summary!=null && mine>=0) summary.put("side",(mask[j] & (1<<mine))==0 ? "B" : "A");
            return sides;
        }
        return List.of();
    }

    @GetMapping
    @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Map<String,Object> board(@AuthenticationPrincipal Long uid) {
        var time=now();
        var prefs=community.settings(uid);
        var slots=db.rows(OPEN_SLOTS+"""
            and s.start_at>? and s.start_at<? and v.owner_id<>?
            and not exists(select 1 from community_links l where l.state='blocked' and
              ((l.uid=? and l.target=v.owner_id) or (l.target=? and l.uid=v.owner_id)))
            order by s.start_at,s.price
            """,time,time.plusDays(31),uid,uid,uid);
        for(var slot:slots){
            slot.remove("owner_id");
            slot.put("end",slot.remove("end_at").toString());
            slot.put("start",slot.remove("start_at").toString());
        }
        var games=db.rows("""
            select g.id,g.sport,g.location,g.start_at,g.capacity,g.budget,g.captain,g.slot_id,g.cancelled,
              s.price, s.end_at, v.name, s.play_id, s.paid, p.seats
            from play_games g
            left join play_parties p on p.game=g.id and p.uid=?
            left join community_slots s on s.id=g.slot_id
            left join community_venues v on v.id=s.venue
            where (p.uid is not null and g.start_at>?) or
            (not g.cancelled and g.start_at>? and not exists(
              select 1 from play_parties m where m.game=g.id and
              (exists(select 1 from community_accounts a where a.uid=m.uid and a.suspended)
               or exists(select 1 from community_links l where l.state='blocked' and
                ((l.uid=m.uid and l.target=?) or (l.target=m.uid and l.uid=?))))))
            order by g.start_at,g.id
            """,uid,time.minusDays(14),time,uid,uid);
        var groups=new HashMap<Long,List<Integer>>();
        var mine=new HashMap<Long,Integer>();
        db.rows("""
            select p.game,p.seats,p.uid from play_parties p join play_games g on g.id=p.game
            where g.start_at>? order by p.game,p.id
            """,time.minusDays(14)).forEach(r->{
                var id=(Long)r.get("game");
                var party=groups.computeIfAbsent(id,k->new ArrayList<>());
                if(uid.equals(r.get("uid"))) mine.put(id,party.size());
                party.add((Integer)r.get("seats"));
            });
        var ids=new HashSet<Object>();
        for(var s:slots) ids.add(s.get("id"));
        for(var g:games) {
            var start=(LocalDateTime)g.remove("start_at");
            var parties=groups.getOrDefault(g.get("id"),List.of());
            int half=(int)g.get("capacity")/2;
            g.put("teams",arrange(parties,half,mine.getOrDefault(g.get("id"),-1),g));
            int fits=0;
            for(int i=1;i<=half;i++){
                var candidate=new ArrayList<>(parties);
                candidate.add(i);
                if(teams(candidate,half).isEmpty()) break;
                fits=i;
            }
            g.put("fits",fits);
            g.put("joined",parties.stream().mapToInt(i->i).sum());
            g.put("start",start.toString());
            if(g.get("end_at")!=null) g.put("end",g.remove("end_at").toString());
            g.put("past",!start.isAfter(time));
            g.put("lead",uid.equals(g.remove("captain")));
            g.put("booked",g.get("id").equals(g.remove("play_id")) && !Boolean.TRUE.equals(g.get("cancelled")));
            g.put("lost",g.get("slot_id")!=null && !Boolean.TRUE.equals(g.get("booked")) && !ids.contains(g.get("slot_id")));
            if(!(boolean)g.get("lead") || !(boolean)g.get("booked")) g.put("paid",false);
        }
        var owner=db.rows("""
            select v.name,count(*) as bookings,sum(s.price) as amount,
            sum(case when s.paid then s.price else 0 end) as settled
            from community_venues v join community_slots s on s.venue=v.id
            join play_games g on s.play_id=g.id and g.slot_id=s.id and g.captain=s.booked_by and not g.cancelled
            where v.owner_id=? group by v.id,v.name
            """,uid);
        return Map.of("games",games,"slots",slots,"now",time.toString(),"city",prefs.city(),
            "sport",prefs.sport(),"owner",owner);
    }

    private void available(long uid,LocalDateTime start) {
        check(!db.exists("""
            play_parties p join play_games g on g.id=p.game
            where p.uid=? and g.start_at=? and not g.cancelled
            """,uid,start),"Tu as déjà confirmé un groupe à cette heure.");
    }

    private Map<String,Object> slot(long id,long uid,String sport,LocalDateTime start,int budget,int capacity) {
        var choices=db.rows(OPEN_SLOTS+" and s.id=? for update",id);
        check(!choices.isEmpty(),"Ce créneau n’est plus disponible.");
        var s=choices.get(0);
        long owner=(long)s.get("owner_id");
        allow(owner!=uid && !db.blocked(owner,uid));
        check(start.equals(s.get("start_at")) && fold(sport).equals(fold((String)s.get("sport")))
            && (int)s.get("price")<=budget*capacity,"Terrain, heure ou tarif incompatibles.");
        return s;
    }

    @PostMapping
    public Map<String,Long> create(@AuthenticationPrincipal Long uid,@RequestBody Map<String,Object> body) {
        String sport=field(body,"sport",2,30);
        require(SPORTS.contains(sport),"Choisis un sport proposé.");
        int capacity=number(body,"capacity",2,22), seats=number(body,"seats",1,capacity/2);
        require(capacity%2==0,"Les deux équipes doivent être de même taille.");
        int budget=number(body,"budget",0,5000);
        LocalDateTime start;
        try {start=LocalDateTime.parse(field(body,"start",16,19));}
        catch(java.time.format.DateTimeParseException e){throw new com.isport.exception.ApiException(
            org.springframework.http.HttpStatus.BAD_REQUEST,"Horaire invalide.");}
        var time=now();
        require(start.getSecond()==0 && start.isAfter(time) && start.isBefore(time.plusDays(31)),
            "Choisis une heure à venir dans les 30 prochains jours.");
        String location=field(body,"location",2,200);
        require(fold(location).length()>=2,"Précise le lieu.");
        db.lockUser(uid);
        available(uid,start);
        check(db.count("select count(*) from play_games where captain=? and start_at>? and not cancelled",uid,time)<8,
            "Tu organises déjà huit parties à venir.");
        Long pitch=null;
        if(body.get("slot")!=null) {
            pitch=id(Collections.singletonMap("id",body.get("slot")));
            var s=slot(pitch,uid,sport,start,budget,capacity);
            location=(String)s.get("location");
        }
        long game=db.insert("""
            insert into play_games(captain,sport,location,start_at,capacity,budget,slot_id) values(?,?,?,?,?,?,?)
            """,uid,sport,location,start,capacity,budget,pitch);
        db.insert("insert into play_parties(game,uid,seats) values(?,?,?)",game,uid,seats);
        return Map.of("id",game);
    }

    private void notifyGroups(long game,long except,String message){
        for(long user:db.sql.queryForList("select uid from play_parties where game=? and uid<>?",Long.class,game,except))
            if(community.settings(user).updates()) community.notice(user,"MATCH",message,null);
    }

    @PutMapping
    public Object change(@AuthenticationPrincipal Long uid,@RequestBody Map<String,Object> b) {
        long game=id(b);
        String action=field(b,"action",3,10);
        db.lockUser(uid);
        var g=db.one("select * from play_games where id=? for update",game);
        var start=(LocalDateTime)g.get("start_at");
        boolean lead=uid.equals(g.get("captain"));
        check(!(boolean)g.get("cancelled") && start.isAfter(now()),"La partie est terminée ou annulée.");
        var pitch=(Long)g.get("slot_id");
        boolean booked=pitch!=null && Long.valueOf(game).equals(
            db.one("select play_id from community_slots where id=? for update",pitch).get("play_id"));
        int cap=(int)g.get("capacity"),budget=(int)g.get("budget");
        int total=db.sql.queryForObject("select coalesce(sum(seats),0) from play_parties where game=?",Integer.class,game);
        String sport=(String)g.get("sport");
        String title="#"+game+" · "+sport+" · "+start.toString().replace('T',' ')+" · ";
        var members=db.sql.queryForList("select uid from play_parties where game=?",Long.class,game);
        switch(action) {
            case "join" -> {
                int seats=number(b,"seats",1,cap/2);
                var sizes=new ArrayList<>(db.sql.queryForList("select seats from play_parties where game=?",Integer.class,game));
                sizes.add(seats);
                check(!teams(sizes,cap/2).isEmpty(),"Pas de place pour le groupe entier dans la même équipe.");
                check(!booked && total+seats<=cap,"Il n’y a plus assez de places pour le groupe entier.");
                available(uid,start);
                for(long member:members) allow(!db.blocked(uid,member) && !db.suspended(member));
                if(pitch!=null) slot(pitch,uid,sport,start,budget,cap);
                check(number(b,"budget",0,5000)>=budget,"Le plafond de la partie dépasse ton budget.");
                db.insert("insert into play_parties(game,uid,seats) values(?,?,?)",game,uid,seats);
                notifyGroups(game,uid,title+(total+seats==cap?"Groupe complet. Le terrain reste à confirmer.":
                    (total+seats)+"/"+cap+" places confirmées."));
            }
            case "leave" -> {
                allow(!lead && members.contains(uid));
                check(!booked,"Le terrain est réservé. Le capitaine doit d’abord annuler la réservation.");
                db.sql.update("delete from play_parties where game=? and uid=?",game,uid);
                notifyGroups(game,uid,title+"Un groupe s’est retiré.");
            }
            case "detach" -> {
                allow(lead);
                check(pitch!=null && !booked,"Vérifie le créneau actuel.");
                check(!db.exists("community_slots where id=? and booked_by is null and not closed",pitch),
                    "Ce créneau est toujours libre.");
                db.sql.update("update play_games set slot_id=null where id=?",game);
                notifyGroups(game,uid,title+"Créneau indisponible. Recherche d’un autre terrain au même endroit.");
            }
            case "release" -> {
                allow(lead);
                check(booked,"Pas de terrain réservé.");
                venues.reserve(uid,Map.of("id",pitch,"action","cancel"));
            }
            case "cancel" -> {
                allow(lead);
                check(!booked,"Annule d’abord la réservation dans Mes réservations.");
                db.sql.update("update play_games set cancelled=true where id=?",game);
                notifyGroups(game,uid,title+"Partie annulée.");
            }
            case "book" -> {
                allow(lead);
                check(!booked && total==cap,"La partie doit être complète et sans réservation.");
                long selected=id(Collections.singletonMap("id",b.get("slot")));
                check(pitch==null || pitch==selected,"Détache d’abord le créneau indisponible.");
                var s=slot(selected,uid,sport,start,budget,cap);
                check(fold((String)s.get("location")).contains(fold((String)g.get("location"))),
                    "Le terrain ne correspond pas au lieu annoncé.");
                check(number(b,"price",1,5000)==(int)s.get("price"),"Le tarif a changé. Vérifie la réservation.");
                for(long member:members) allow(!db.suspended(member) && !db.blocked(member,(Long)s.get("owner_id"))
                    && !s.get("owner_id").equals(member));
                venues.reserve(uid,Map.of("id",selected,"action","book"));
                db.sql.update("update play_games set slot_id=? where id=?",selected,game);
                db.sql.update("update community_slots set play_id=? where id=?",game,selected);
                notifyGroups(game,uid,title+"Terrain réservé · "+s.get("name")+" · "+s.get("location"));
            }
            default -> require(false,"Action invalide.");
        }
        return Map.of("id",game);
    }
}
