package com.ebank.credittelegram;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
class TelegramFlow {
    private static final Pattern LINK = Pattern.compile("(?i)^(?:/link|associer|lier)\\s+([A-Za-z0-9_-]{20,})$");
    private static final String HELP = "Bonjour ! Je suis votre assistant E-Bank. 😊\n"
            + "Vous pouvez me dire :\n• Je veux demander un crédit\n"
            + "• Je souhaite emprunter 15 000 DH sur 12 mois\n• Quel est le statut de mes demandes ?\n"
            + "Pour associer votre compte, générez un code dans Angular et envoyez /link CODE."
            + "\nVous pouvez annuler à tout moment avant confirmation.";
    private static final String AMOUNT = "Quel montant souhaitez-vous emprunter (MAD) ? Par exemple : 15 000 DH.";
    private static final String DURATION = "Sur quelle durée souhaitez-vous rembourser ? (1 à 360 mois, par exemple 12 mois ou 2 ans.)";
    private final McpClient mcp;
    private final Map<Long, Draft> drafts = new ConcurrentHashMap<>();

    record Draft(BigDecimal amount, Integer duration, UUID id, Instant expires) {}

    TelegramFlow(McpClient mcp) { this.mcp = mcp; }

    private Draft draft(BigDecimal amount, Integer duration, UUID id) {
        return new Draft(amount, duration, id, Instant.now().plusSeconds(900));
    }

    private String next(long user, BigDecimal amount, Integer duration, UUID id) {
        drafts.put(user, draft(amount, duration, id));
        if (amount == null) return AMOUNT;
        if (duration == null) return DURATION;
        return "Récapitulatif de votre demande :\n• Montant : " + amount.toPlainString()
                + " MAD\n• Durée : " + duration + " mois\n\n"
                + "Pour déposer cette demande, répondez CONFIRMER ou « Je confirme ».\n"
                + "Pour renoncer, dites ANNULER. Aucun dépôt avant confirmation.";
    }

    synchronized String message(long user, String text) {
        String raw = text.strip();
        String s = FrenchCreditLanguage.normalize(raw);
        Draft d = drafts.get(user);
        if (d != null && d.expires().isBefore(Instant.now())) {
            drafts.remove(user);
            d = null;
        }
        try {
            if (FrenchCreditLanguage.cancel(s)) {
                drafts.remove(user);
                return "Demande annulée. Aucun nouveau dépôt n'a été effectué par cette action.";
            }
            var link = LINK.matcher(raw);
            if (link.matches() || raw.startsWith("/link ")) {
                String code = link.matches() ? link.group(1) : raw.substring(6).strip();
                mcp.call("linkTelegram", Map.of("telegramId", user, "code", code));
                drafts.remove(user);
                return "Compte associé ! Vous pouvez maintenant me dire « Je veux un crédit » ou « Montre-moi mes demandes ».";
            }
            if (FrenchCreditLanguage.status(s)) return status(user);
            if (FrenchCreditLanguage.confirm(s)) {
                if (d == null) return "Aucune demande à confirmer. Dites-moi d'abord quel crédit vous souhaitez.";
                if (d.amount() == null || d.duration() == null) return "Il manque encore des informations. " + (d.amount() == null ? AMOUNT : DURATION);
                var c = mcp.call("createCreditRequest", Map.of("telegramId", user, "amount", d.amount(),
                        "duration", d.duration(), "requestId", d.id().toString(), "confirmed", true));
                drafts.remove(user);
                return "Demande enregistrée. Référence : " + c.path("reference").asText()
                        + " — " + label(c.path("status").asText()) + ".\nRetrouvez-la dans votre espace Angular.";
            }
            if (d == null && FrenchCreditLanguage.credit(s)) {
                // Le serveur vérifie que l'identité Telegram est associée avant tout brouillon.
                mcp.call("getMyCreditRequests", Map.of("telegramId", user));
                var values = FrenchCreditLanguage.values(s);
                return next(user, values.amount(), values.duration(), UUID.randomUUID());
            }
            if (d == null) return HELP;
            if (d.amount() != null && d.duration() != null) {
                return "Votre récapitulatif attend une confirmation explicite. Répondez CONFIRMER ou « Je confirme », ou dites ANNULER pour recommencer.";
            }
            if (FrenchCreditLanguage.negated(s)) return "Si vous souhaitez renoncer à ce brouillon, dites ANNULER. Sinon, " + (d.amount() == null ? AMOUNT : DURATION);
            var values = FrenchCreditLanguage.values(s);
            if (d.amount() == null) {
                if (values.amount() == null) {
                    if (values.duration() != null && !values.amountPresent()) return next(user, null, values.duration(), d.id());
                    return "Merci d'indiquer un montant positif, jusqu'à 1 milliard MAD, avec au plus deux décimales. " + AMOUNT;
                }
                Integer duration = values.durationPresent() ? values.duration() : d.duration();
                return next(user, values.amount(), duration, d.id());
            }
            Integer duration = FrenchCreditLanguage.durationAnswer(s, values);
            if (duration == null) return "Durée invalide ou ambiguë. " + DURATION;
            return next(user, d.amount(), duration, d.id());
        } catch (McpClient.ToolError e) {
            return e.getMessage();
        } catch (Exception e) {
            return "Service momentanément indisponible. Consultez vos demandes avant de recommencer. "
                    + "Si le récapitulatif était déjà affiché, réessayez CONFIRMER pour la même demande.";
        }
    }

    private static String label(String status) {
        return switch (status) {
            case "PENDING" -> "En attente";
            case "ACCEPTED" -> "Acceptée";
            case "REFUSED" -> "Refusée";
            default -> status;
        };
    }

    private String status(long user) throws Exception {
        var list = mcp.call("getMyCreditRequests", Map.of("telegramId", user));
        if (list.isEmpty()) return "Vous n'avez aucune demande de crédit pour le moment.";
        StringBuilder b = new StringBuilder("Vos demandes de crédit :\n");
        for (var c : list) {
            String line = c.path("reference").asText() + " : " + label(c.path("status").asText())
                    + " — " + c.path("amount").asText() + " MAD\n";
            if (b.length() + line.length() > 3800) { b.append("Consultez Angular pour la suite."); break; }
            b.append(line);
        }
        return b.toString();
    }
}
