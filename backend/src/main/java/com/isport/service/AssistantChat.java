package com.isport.service;

import java.time.DateTimeException;
import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import com.isport.dto.ChatRequest;
import com.isport.dto.ChatRequest.Context;
import com.isport.dto.ChatRequest.Period;
import com.isport.dto.ChatRequest.Topic;
import com.isport.dto.ChatResponse;
import com.isport.service.AssistantTurn.Intent;

@Service
public class AssistantChat {
    private final RecommendationService recommendations;
    private final ActivityService activity;
    private final GrokClient grok;
    private final OllamaClient ollama;

    public AssistantChat(RecommendationService recommendations, ActivityService activity, GrokClient grok,
                         OllamaClient ollama) {
        this.recommendations = recommendations;
        this.activity = activity;
        this.grok = grok;
        this.ollama = ollama;
    }

    public ChatResponse reply(Long userId, ChatRequest request) {
        String original = ChatFilters.normalize(request.message());
        boolean tunisian = ChatFilters.tunisian(original);
        String text = ChatFilters.criteria(original);
        var previous = request.context();
        // Les boutons et réactualisations ne nécessitent jamais d'appel au fournisseur.
        if (text.equals("actualiser") && previous != null) return results(userId, previous, null, tunisian);
        if (text.equals("trouver une rencontre") || text.equals("nouvelle recherche"))
            return results(userId, Context.events(), null, tunisian);
        if (text.startsWith("mon activite")) {
            var period = ChatFilters.period(text);
            return results(userId, Context.activity(period == null ? Period.WEEK : period), null, tunisian);
        }

        // Aucun basculement d’Ollama vers un fournisseur externe en cas d'échec.
        AssistantTurn turn = grok.isConfigured() ? grok.converse(request) : null;
        var period = ChatFilters.period(text);
        boolean stats = text.matches(".*(9adech|9addech|قداش|combien).*(3malt|لعبت|joue|cree|rejoint).*")
            || text.matches(".*\\b(activite|statistiques?|stats?|bilan|analytics|inscriptions?|inscrit\\w*|"
            + "organis\\w*|crees?|creations?|rejoints?|participe\\w*|mes matchs?|mes rencontres?|mes evenements?)\\b.*");
        boolean followUp = previous != null && previous.topic() == Topic.ACTIVITY
            && text.matches("((et|pour|et pour|و|w) )?(aujourd hui|cette semaine|ce mois( ci)?|demain|ce week end|lyoum|semaine|mois)");
        if (stats || followUp || (turn != null && turn.intent() == Intent.ACTIVITY)) {
            if (period == null && turn != null) period = turn.period();
            if (period == null) period = previous != null && previous.topic() == Topic.ACTIVITY
                ? previous.period() : Period.WEEK;
            return results(userId, Context.activity(period), turn, tunisian);
        }

        if (text.matches(".*\\b(rejoins|inscris moi|inscris nous|reserve moi)\\b.*"))
            return message("Choisis « Rejoindre » sur la fiche de la rencontre pour confirmer ton inscription.", previous, turn);
        String tip = SportTips.answer(request, text, tunisian);
        if (tip != null) return message(tip, previous, null);
        boolean advice = text.matches(".*\\b(comment|pourquoi|conseils?|technique|astuce|regles?|debuter|apprendre|progresser|"
            + "service|ameliorer|entrainer|kifech|كيفاش|تنصحني|نتعلم|السرفيس)\\b.*");
        if (advice && !text.contains("inscription")) return conversation(request, text, tunisian);
        try {
            var filters = ChatFilters.parse(text, previous, turn);
            if (filters != null) return results(userId, filters, turn, tunisian);
        } catch (DateTimeException invalidTime) {
            return message("Cette heure est invalide. Essaie par exemple « après 18h30 ».", previous, null);
        }
        return conversation(request, text, tunisian);
    }

    private ChatResponse conversation(ChatRequest request, String text, boolean tunisian) {
        var previous = request.context();
        AssistantTurn response = grok.isConfigured() ? null : ollama.converse(request);
        if (response != null) return message(response.safeAdvice(), previous, response);
        if (text.contains("service") || text.contains("السرفيس"))
            return message(tunisian ? "ثبّت رمية الكرة وحاول توجّهها للمربّع المقابل بالقطر."
                : "Travaille d’abord un lancer de balle régulier. Vise le carré de service en diagonale.", previous, null);
        if (tunisian) return message("نجم نعاونك تلقى ماتش ولا تشوف نشاطك. شنوّة الرياضة اللي تحبّ عليها؟", previous, null);
        String greeting = text.matches(".*\\b(salut|bonjour|bonsoir|hello|aslema)\\b.*") ? "Salut ! "
            : text.contains("merci") ? "Avec plaisir ! " : "";
        return message(greeting + "Je peux te proposer des rencontres ou faire le point sur tes inscriptions. "
            + "Quel sport aimerais-tu pratiquer ?", previous, null);
    }

    private String engine(AssistantTurn turn) {
        if (turn == null) return "LOCAL";
        return grok.isConfigured() ? "GROK" : "OLLAMA";
    }

    private ChatResponse message(String text, Context context, AssistantTurn turn) {
        return new ChatResponse(text, context, null, null, engine(turn));
    }

    private ChatResponse results(Long userId, Context context, AssistantTurn turn, boolean tunisian) {
        // Une seule référence temporelle, après l'éventuel appel réseau. Pas de cache par utilisateur.
        var now = LocalDateTime.now();
        if (context.topic() == Topic.ACTIVITY) {
            var scope = Context.activity(context.period());
            var stats = activity.overview(userId, scope.period(), now);
            return new ChatResponse(tunisian ? "هذا نشاطك حسب تاريخ بداية الماتشات."
                : "Voici ton activité par date de début des rencontres.", scope,
                null, stats, engine(turn));
        }
        if (context.fromTime() != null && context.beforeTime() != null
                && !context.fromTime().isBefore(context.beforeTime())) {
            return message("La fin du créneau doit suivre le début. Essaie « entre 18h et 21h » ou « sans horaire ».",
                context, null);
        }
        var events = recommendations.search(userId, context, now);
        String answer = events.isEmpty()
            ? "Je n’ai trouvé aucune place qui corresponde. " + question(turn, "Tu veux élargir la recherche ?")
            : (events.size() == 1 ? "Voici une rencontre disponible." : "Voici mes suggestions avec des places libres.")
                + question(turn, "");
        if (tunisian) answer = events.isEmpty() ? "ما لقيتش ماتش بالشروط هاذي. تحب تبدّل الوقت ولا البلاصة؟"
            : "هاو شنوّة لقيتلك من ماتشات فيها بلايص.";
        return new ChatResponse(answer, context, events, null, engine(turn));
    }

    private String question(AssistantTurn turn, String fallback) {
        if (turn == null || turn.question() == null) return fallback;
        var question = turn.question().strip();
        if (!question.matches("(Quel(le)?s? |Tu préfères )[\\p{L} ’',-]{3,105}\\?")) return fallback;
        return (fallback.isEmpty() ? " " : "") + question;
    }
}
