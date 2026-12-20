package com.isport.service;

import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import com.isport.dto.ChatRequest;
import com.isport.dto.ChatRequest.Period;

record AssistantTurn(Intent intent, Period period, String sport, String location,
                     LocalTime fromTime, LocalTime beforeTime, String question, String advice) {
    enum Intent { ACTIVITY, EVENTS, HELP, ADVICE }

    boolean validFor(ChatRequest request) {
        if (intent == null) return false;
        if (location != null && (location.length() > 80 || location.isBlank()
                || !request.message().toLowerCase(Locale.ROOT).contains(location.toLowerCase(Locale.ROOT)))) {
            return false;
        }
        return sport == null || List.of("Football", "Basketball", "Volley-ball", "Tennis",
            "Padel", "Running", "Autre").contains(sport);
    }

    // Les horaires, inscriptions, résultats et fiches sont exclusivement rédigés par le serveur.
    String safeAdvice() {
        if (intent != Intent.ADVICE || advice == null || advice.isBlank() || advice.length() > 500
                || advice.matches("(?isu).*(\\d|[@:/<>]|inscri|rejoin|annul|réserv|organis|place[s]? libre|"
                    + "disponib|événement|rencontre|demain|aujourd|crédit|paiement|password|secret|"
                    + "iSport|the user|as an ai|réponds en|your account|ton compte|ton activité|"
                    + "register|join|booked|slot|event|مسجل|سجلت|موعد|متاح|بلايص|حجز|غدوة).*")) return null;
        if (advice.matches("(?isu).*\\b([\\p{L}]{3,})\\s+\\1\\b.*")
                || advice.matches("(?isu).*(the user|okay,|instructions?|system prompt|mot de passe|thinking|no_think).*"))
            return null;
        return advice.strip();
    }
}
