package com.isport.service;

import java.text.Normalizer;
import java.time.LocalTime;
import java.util.Locale;
import java.util.regex.Pattern;

import com.isport.dto.ChatRequest.Context;
import com.isport.dto.ChatRequest.Period;
import com.isport.dto.ChatRequest.Topic;

// Compréhension locale des critères, utilisée aussi pour conserver les précisions explicites
// quand le modèle ne les reconnaît pas. La conversation reste dans l'onglet de l'utilisateur.
final class ChatFilters {
    private static final Pattern TIME = Pattern.compile(
        "\\b(?:(avant|jusqu a|apres|des|a partir de|a|entre|et) )?(\\d{1,2})\\s*(?:h(?:eures?)?|:)\\s*(\\d{2})?\\b");
    private static final Pattern LOCATION = Pattern.compile(
        "\\b(?:a|au|vers|pres de|du cote de|sur|fi) ([a-z][a-z0-9 ]{0,79}?)"
        + "(?= (?:apres|avant|des|a|demain|aujourd hui|ce|cette|plutot|pour|le|la semaine|entre|et|en|svp|s il|\\d+h)\\b|$)");
    private static final Pattern CITY = Pattern.compile(
        "\\b(ariana|la marsa|tunis|sousse|sfax|bizerte|carthage|el menzah|nabeul|ben arous|manouba|hammamet)\\b");

    static String normalize(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "").replaceAll("[^\\p{L}\\d:]+", " ").strip();
    }

    static boolean tunisian(String text) {
        return text.matches(".*[\\p{IsArabic}].*") || text.matches(".*\\b(n7eb|nheb|chnowa|chnoua|kifech|9addech|9adech|chniya)\\b.*");
    }

    static String criteria(String text) {
        return text.replace("البادل", "padel").replace("بادل", "padel").replace("البادال", "padel")
            .replace("التنس", "tennis").replace("تنس", "tennis").replace("كورة", "football")
            .replace("فوت", "football").replace("كرة القدم", "football").replace("الباسكات", "basket")
            .replace("الجري", "running").replace("اريانة", "ariana")
            .replace("تونس", "tunis").replace("المرسى", "la marsa").replace("سوسة", "sousse")
            .replace("بنزرت", "bizerte").replace("صفاقس", "sfax")
            .replace("غدوة", "demain").replace("ghodwa", "demain").replace("اليوم", "lyoum")
            .replace("lyom", "lyoum").replace("semaine hedhi", "semaine").replace("jem3a", "semaine")
            .replace("الاسبوع", "semaine").replace("الجمعة", "semaine").replace("هالشهر", "mois")
            .replace("الشهر", "mois").replace("chhar", "mois").replace("الليلة", "ce soir")
            .replaceAll("(بعد|ba3d) (\\d{1,2})(?![\\dh:])", "apres $2h")
            .replace("بعد", "apres").replace("ba3d", "apres").replace("قبل", "avant")
            .replace("ماتش", "match").replace("نلعب", "jouer").replace("nal3eb", "jouer")
            .replace("نشاطي", "activite").replace("تسجيلاتي", "inscriptions").replace("نظمت", "organise");
    }

    static boolean placeMatches(String place, String location) {
        return (" " + criteria(normalize(place)) + " ").contains(" " + criteria(normalize(location)) + " ");
    }

    static String sport(String text) {
        if (text.matches(".*\\bpadel\\b.*")) return "Padel";
        if (text.matches(".*\\btennis\\b.*")) return "Tennis";
        if (text.matches(".*\\b(foot(ball)?|soccer)\\b.*")) return "Football";
        if (text.matches(".*\\bbasket( ?ball)?\\b.*")) return "Basketball";
        if (text.matches(".*\\bvolley( ?ball)?\\b.*")) return "Volley-ball";
        if (text.matches(".*\\b(running|course a pied|courir|jogging)\\b.*")) return "Running";
        if (text.matches(".*\\b(natation|rugby|badminton|handball|boxe|cyclisme|yoga)\\b.*"))
            return text.replaceFirst(".*\\b(natation|rugby|badminton|handball|boxe|cyclisme|yoga)\\b.*", "$1");
        return null;
    }

    static boolean sportMatches(String sport, String preference) {
        var alias = sport(criteria(normalize(sport)));
        return normalize(alias == null ? sport : alias).equals(normalize(preference));
    }

    static Period period(String text) {
        if (text.contains("demain")) return Period.TOMORROW;
        if (text.matches(".*\\b(aujourd hui|aujourdhui|ce soir|ce matin|cet apres midi|lyoum)\\b.*")) return Period.TODAY;
        if (text.contains("week end") || text.contains("weekend")) return Period.WEEKEND;
        if (text.contains("semaine")) return Period.WEEK;
        if (text.contains("mois")) return Period.MONTH;
        if (text.matches(".*(toutes les dates|n importe quand|peu importe le jour).*")) return Period.ANY;
        return null;
    }

    static Context parse(String text, Context previous, AssistantTurn turn) {
        var base = previous != null && previous.topic() == Topic.EVENTS ? previous : Context.events();
        var period = period(text);
        if (period == null && turn != null) period = turn.period();
        var sport = sport(text);
        if (sport == null && turn != null) sport = turn.sport();
        String location = null;
        var place = LOCATION.matcher(text);
        var city = CITY.matcher(text);
        if (city.find()) {
            location = city.group();
        } else {
            while (place.find()) {
                String candidate = place.group(1);
                if (!candidate.startsWith("partir de") && !candidate.equals("pied") && sport(candidate) == null)
                    location = candidate;
            }
            if (location == null && turn != null) location = turn.location();
        }

        LocalTime from = turn == null ? null : turn.fromTime();
        LocalTime before = turn == null ? null : turn.beforeTime();
        boolean range = text.contains("entre ");
        var times = TIME.matcher(text);
        while (times.find()) {
            var time = LocalTime.of(Integer.parseInt(times.group(2)),
                times.group(3) == null ? 0 : Integer.parseInt(times.group(3)));
            var prefix = times.group(1);
            if ("avant".equals(prefix) || "jusqu a".equals(prefix) || (range && "et".equals(prefix))) {
                before = time;
            } else {
                from = time;
            }
        }
        if (from == null && before == null) {
            if (text.contains("matin")) before = LocalTime.NOON;
            else if (text.contains("soir")) from = LocalTime.of(18, 0);
            else if (text.contains("apres midi")) {
                from = LocalTime.NOON;
                before = LocalTime.of(18, 0);
            }
        }

        boolean anyTime = text.matches(".*(sans horaire|toute la journee|peu importe l heure|n importe quelle heure).*");
        boolean anywhere = text.matches(".*(partout|toutes les villes|sans lieu|peu importe (le lieu|la ville)).*");
        boolean anySport = text.matches(".*(tous les sports|peu importe le sport|n importe quel sport).*");
        boolean search = text.matches(".*\\b(matchs?|rencontres?|evenements?|cherche|trouve|jouer|propose|suggestions?|recommande|disponibles?)\\b.*");
        if (!search && !anyTime && !anywhere && !anySport && from == null && before == null && sport == null
                && location == null && period == null && (turn == null || turn.intent() != AssistantTurn.Intent.EVENTS)) {
            return null;
        }
        if (from == null && !text.contains("matin")) from = base.fromTime();
        if (before == null && !text.contains("soir")) before = base.beforeTime();
        return new Context(Topic.EVENTS, period == null ? base.period() : period,
            anySport ? null : sport == null ? base.sport() : sport,
            anywhere ? null : location == null ? base.location() : location,
            anyTime ? null : from, anyTime ? null : before);
    }
}
