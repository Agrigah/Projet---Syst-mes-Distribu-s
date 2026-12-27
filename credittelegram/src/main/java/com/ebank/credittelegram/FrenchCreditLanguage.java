package com.ebank.credittelegram;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Interprétation locale de phrases courantes, sans exécuter d'outil MCP. */
final class FrenchCreditLanguage {
    private static final Pattern DURATION = Pattern.compile("(?<![\\p{L}\\d])([+-]?\\d+(?:[.,]\\d+)?)\\s*(mois|ans?|annees?)\\b");
    private static final Pattern NUMBER = Pattern.compile("(?<![\\p{L}\\d.,])[+-]?\\d+(?: \\d{3})*(?:[.,]\\d+)?(?=$|[^\\p{L}\\d.,]|(?:mad|dhs?|dirhams?)\\b)");
    private static final Pattern UNSUPPORTED_AMOUNT = Pattern.compile("\\b(mille|millions?|milliards?|euros?|dollars?|usd|eur)\\b|[€$]");
    private static final Pattern CREDIT = Pattern.compile("\\b(credit|pret|emprunt|emprunter)\\b");
    private static final Pattern CREATE = Pattern.compile("\\b(veux|voudrais|souhaite|aimerais|besoin|creer|cree|demander|demande|deposer|depose|obtenir|emprunter|faire|fais|nouveau|nouvelle|prendre|prends)\\b");
    private static final Pattern STATUS = Pattern.compile("\\b(statut|status|suivi|suivre|avancement|etat|mes demandes|mes credits|mes prets|ou en est|ou en sont)\\b");
    private static final Pattern NEGATION = Pattern.compile("\\b(ne|pas|plus|jamais|sans|non)\\b|\\bn'");
    private static final Pattern CANCEL = Pattern.compile("\\b(annuler|annule|abandonner|abandonne|arreter|arrete|stop)\\b");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000000");

    private FrenchCreditLanguage() {}

    static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).replace('\u2019', '\'').replace('\u00a0', ' ').replace('\u202f', ' ')
                .replaceAll("\\s+", " ").strip();
    }

    private static String simple(String s) { return s.replaceAll("[.!?]+$", "").strip(); }
    static boolean negated(String s) { return NEGATION.matcher(s).find(); }
    static boolean credit(String s) {
        return s.equals("/credit") || (!negated(s) && CREDIT.matcher(s).find()
                && (CREATE.matcher(s).find() || simple(s).matches("(?:un |une demande de )?(credit|pret|emprunt)")));
    }
    static boolean status(String s) { return s.equals("/status") || (!negated(s) && STATUS.matcher(s).find()); }
    static boolean cancel(String s) { return s.equals("/cancel") || (!negated(s) && CANCEL.matcher(s).find()); }

    // Une formulation explicitement affirmative et entière est obligatoire.
    static boolean confirm(String s) {
        return !s.contains("?") && simple(s).matches("(?:oui,? )?(?:confirmer|je confirme(?: (?:la|ma|cette) demande(?: de credit)?)?|confirme ma demande)");
    }

    record Values(BigDecimal amount, boolean amountPresent, Integer duration, boolean durationPresent) {}

    static Values values(String s) {
        var matcher = DURATION.matcher(simple(s));
        Integer duration = null;
        boolean durationPresent = false;
        StringBuffer rest = new StringBuffer();
        while (matcher.find()) {
            if (durationPresent) duration = null;
            else {
                try {
                    int n = new BigDecimal(matcher.group(1).replace(',', '.')).intValueExact();
                    if (!matcher.group(2).equals("mois")) n = Math.multiplyExact(n, 12);
                    if (n >= 1 && n <= 360) duration = n;
                } catch (ArithmeticException | NumberFormatException ignored) {}
            }
            durationPresent = true;
            matcher.appendReplacement(rest, " ");
        }
        matcher.appendTail(rest);

        BigDecimal amount = null;
        boolean amountPresent = false;
        var numbers = NUMBER.matcher(rest);
        while (numbers.find()) {
            if (amountPresent) amount = null;
            else {
                try {
                    var n = new BigDecimal(numbers.group().replace(" ", "").replace(',', '.'));
                    if (n.signum() > 0 && n.compareTo(MAX_AMOUNT) <= 0 && n.scale() <= 2) amount = n;
                } catch (NumberFormatException ignored) {}
            }
            amountPresent = true;
        }
        if (UNSUPPORTED_AMOUNT.matcher(rest).find()) return new Values(null, true, duration, durationPresent);
        return new Values(amount, amountPresent, duration, durationPresent);
    }

    static Integer durationAnswer(String s, Values values) {
        if (values.durationPresent()) return values.amountPresent() ? null : values.duration();
        if (values.amount() == null || !s.matches("(?:sur |pour |pendant )?\\d+")) return null;
        try {
            int n = values.amount().intValueExact();
            return n >= 1 && n <= 360 ? n : null;
        } catch (ArithmeticException e) { return null; }
    }
}
