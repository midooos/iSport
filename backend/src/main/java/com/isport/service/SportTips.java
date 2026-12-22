package com.isport.service;

import com.isport.dto.ChatRequest;

// Réponses courtes pour les gestes de base. Les relances utilisent le dernier sport évoqué.
final class SportTips {
    private SportTips() {}

    static String answer(ChatRequest request, String text, boolean tunisian) {
        if (text.matches(".*(communiquer sur le terrain|comment jouer en equipe|communiquer en equipe).*")) {
            return "Mettez-vous d’accord sur des appels courts avant de jouer. Annonce « à moi » quand tu prends la balle et appelle ton partenaire par son prénom pour demander une passe.";
        }
        if (text.contains("coup droit") && !text.contains("match")) {
            return "Prépare ta raquette dès que tu vois la trajectoire. Ajuste tes appuis avec de petits pas, frappe devant toi et vise une grande zone au centre.";
        }
        String sport = ChatFilters.sport(text);
        if (sport == null && request.previous() != null) {
            var previous = request.previous();
            for (int i = previous.size() - 1; sport == null && i >= 0; i--) {
                sport = ChatFilters.sport(ChatFilters.criteria(ChatFilters.normalize(previous.get(i))));
            }
        }
        if (sport == null && request.context() != null) sport = request.context().sport();
        if (sport == null) return null;
        if (text.matches(".*(service|servir|سرفيس|ارسال).*")) {
            if (sport.equals("Tennis")) return tunisian
                ? "تدرّب على رمية الكورة وحدها باش تجيك ديما في نفس البلاصة. بعد اضرب بشويّة واستهدف مربّع الإرسال المقابل بالقطر."
                : "Répète le lancer de balle sans frapper pour le stabiliser. Puis sers doucement vers le milieu du carré de service en diagonale.";
            if (sport.equals("Padel")) return tunisian
                ? "خلّي الكورة تنقز قبل الضربة. اضربها من تحت، في مستوى الحزام ولا أوطى، للمربّع المقابل بالقطر."
                : "Au padel, laisse rebondir la balle avant de la frapper à hauteur de ceinture ou plus bas. Vise le carré de service en diagonale.";
        }
        if (!text.matches(".*(debut|commenc|premiere fois|apprend|novice|initier|نبدا|نتعلم|مبتد|nebda|net3al).*"))
            return null;
        return switch (sport) {
            case "Tennis" -> tunisian
                ? "ابدا قريب للشبكة مع صاحبك. حاولوا ترجعوا الكورة بشويّة لوسط الملعب بعد ما تنقز مرّة، وبعد ابعدوا على الشبكة بالتدريج."
                : "Commence en mini-tennis avec un partenaire, près du filet. Après un rebond, renvoie doucement la balle au centre. Recule quand vous arrivez à tenir l’échange.";
            case "Padel" -> tunisian
                ? "ابدا بضربات قصيرة لوسط الملعب. تحرّك مع شريكك وخلّي الكورة تنقز قبل ما تضربها."
                : "Commence par des échanges tranquilles au centre, avec un geste court. Avance et recule avec ton partenaire pour couvrir le terrain ensemble.";
            case "Football" -> tunisian ? "تمرّن على التمرير بداخل الساق مع صاحبك، واستقبل الكورة في اتّجاه التمريرة الجاية."
                : "Travaille la passe courte avec un partenaire. Contrôle le ballon vers ta prochaine cible, puis passe avec l’intérieur du pied.";
            case "Basketball" -> tunisian ? "ابدا بالدريبل بيدك اليمين وبعد باليسار، وحاول تشوف قدّامك."
                : "Dribble sur place de chaque main, le regard devant toi. Essaie ensuite en marchant avant d’accélérer.";
            case "Running" -> tunisian ? "بدّل بين المشي والجري الخفيف بنسق يخليك تنجم تحكي."
                : "Alterne marche et course tranquille sur un trajet court. Garde une allure qui te permet de parler.";
            default -> null;
        };
    }
}
