package com.isport.community;

import com.isport.exception.ApiException;
import static org.springframework.http.HttpStatus.*;
import static com.isport.community.CommunityStore.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.core.io.ClassPathResource;
import org.springframework.context.annotation.DependsOn;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import java.sql.Timestamp;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

@Component
@DependsOn("entityManagerFactory")
public class CommunityStore {
    final JdbcTemplate sql;
    public CommunityStore(JdbcTemplate sql) {
        this.sql = sql;
        new ResourceDatabasePopulator(new ClassPathResource("community.sql")).execute(sql.getDataSource());
    }

    static LocalDateTime now() { return LocalDateTime.now(ZoneId.of("Africa/Tunis")); }

    static void require(boolean valid, String message) {
        if (!valid) throw new ApiException(BAD_REQUEST, message);
    }
    static void allow(boolean valid) {
        if (!valid) throw new ApiException(FORBIDDEN, "Action non autorisée.");
    }
    static void check(boolean ok, String message) {
        if (!ok) throw new ApiException(CONFLICT, message);
    }
    static String field(Map<String,Object> body, String key, int min, int max) {
        Object value = body.getOrDefault(key, "");
        require(value instanceof String, "Champ invalide : " + key);
        String s = value.toString().strip();
        require(s.length() >= min && s.length() <= max, "Longueur invalide : " + key);
        return s;
    }
    static int number(Map<String,Object> body, String key, int min, int max) {
        Object n = body.get(key);
        require(n instanceof Integer && (int)n >= min && (int)n <= max, "Valeur invalide : " + key);
        return (int)n;
    }
    static long id(Map<String,Object> b) {
        Object n = b.get("id");
        require((n instanceof Integer || n instanceof Long) && ((Number)n).longValue()>0,"Identifiant invalide.");
        return ((Number)n).longValue();
    }
    long count(String query, Object... args) { return sql.queryForObject(query, Long.class, args); }
    boolean exists(String query, Object... args) { return count("select count(*) from "+query,args)>0; }
    public boolean suspended(long uid) { return exists("community_accounts where uid=? and suspended",uid); }
    boolean admin(long uid) { return exists("community_admin where uid=?",uid); }
    boolean blocked(long a, long b) {
        return exists("community_links where ((uid=? and target=?) or (uid=? and target=?)) and state='blocked'",a,b,b,a);
    }
    void lockUser(long uid) { one("select id from users where id=? for update",uid); }
    long insert(String query, Object... args) {
        var key = new GeneratedKeyHolder();
        sql.update(conn -> {
            PreparedStatement ps = conn.prepareStatement(query,new String[]{"id"});
            for (int i=0;i<args.length;i++) ps.setObject(i+1,args[i]);
            return ps;
        },key);
        return key.getKey().longValue();
    }
    // Quoted column labels keep the JSON names identical on PostgreSQL and H2.
    List<Map<String,Object>> rows(String query,Object... args) {
        return sql.query(query,(ResultSet rs,int index)->{
            var row = new LinkedHashMap<String,Object>();
            var metadata = rs.getMetaData();
            for(int i=1;i<=metadata.getColumnCount();i++){
                String name = metadata.getColumnLabel(i);
                if(name.equals(name.toUpperCase(Locale.ROOT))) name=name.toLowerCase(Locale.ROOT);
                Object v = rs.getObject(i);
                if(v instanceof Timestamp ts) v=ts.toLocalDateTime();
                if(v instanceof java.sql.Date d) v=d.toLocalDate();
                row.put(name,v);
            }
            return row;
        },args);
    }
    Map<String,Object> one(String query,Object... args) {
        var found=rows(query,args);
        if(found.isEmpty()) throw new ApiException(NOT_FOUND,"Élément introuvable.");
        return found.get(0);
    }
}
