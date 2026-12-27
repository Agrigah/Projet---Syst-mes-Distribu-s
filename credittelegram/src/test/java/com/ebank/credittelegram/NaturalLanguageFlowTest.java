package com.ebank.credittelegram;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class NaturalLanguageFlowTest {
    private final McpClient mcp = mock(McpClient.class);
    private final TelegramFlow bot = new TelegramFlow(mcp);
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach void prepare() throws Exception {
        when(mcp.call(eq("getMyCreditRequests"), anyMap())).thenReturn(json.createArrayNode());
        when(mcp.call(eq("createCreditRequest"), anyMap())).thenReturn(json.readTree("{\"reference\":\"CR-NATUREL\",\"status\":\"PENDING\"}"));
    }

    @Test void completeSentenceRequiresSeparateConfirmation() throws Exception {
        String reply = bot.message(42, "Bonjour, crée-moi un crédit de 15 000 DH sur 12 mois");
        assertTrue(reply.contains("15000 MAD"));
        assertTrue(reply.contains("12 mois"));
        bot.message(42, "oui");
        bot.message(42, "Je ne confirme pas");
        bot.message(42, "Je confirme ?");
        verify(mcp, never()).call(eq("createCreditRequest"), anyMap());
        assertTrue(bot.message(42, "Oui, je confirme.").contains("CR-NATUREL"));
        verify(mcp).call(eq("createCreditRequest"), argThat(args ->
                Long.valueOf(42).equals(args.get("telegramId")) && new BigDecimal("15000").equals(args.get("amount"))
                && Integer.valueOf(12).equals(args.get("duration")) && Boolean.TRUE.equals(args.get("confirmed"))));
        bot.message(42, "Je confirme");
        verify(mcp, times(1)).call(eq("createCreditRequest"), anyMap());
    }

    @Test void conversationalFollowupsAndFrenchNumbers() throws Exception {
        assertTrue(bot.message(42, "Bonjour").contains("assistant E-Bank"));
        assertTrue(bot.message(42, "Bonjour, je veux un crédit").contains("montant"));
        assertTrue(bot.message(42, "Je souhaite emprunter 12 500,50 dirhams").contains("durée"));
        String recap = bot.message(42, "Sur 2 ans");
        assertTrue(recap.contains("12500.50 MAD"));
        assertTrue(recap.contains("24 mois"));
        assertTrue(bot.message(42, "Annule ma demande").contains("annulée"));
        bot.message(42, "Je confirme");
        verify(mcp, never()).call(eq("createCreditRequest"), anyMap());
    }

    @Test void naturalStatusUsesVerifiedTelegramIdentity() throws Exception {
        when(mcp.call(eq("getMyCreditRequests"), anyMap())).thenReturn(json.readTree("[{\"reference\":\"CR-1\",\"status\":\"ACCEPTED\",\"amount\":15000}]"));
        assertTrue(bot.message(42, "Quel est le statut de mes demandes ?").contains("Acceptée"));
        verify(mcp).call("getMyCreditRequests", Map.of("telegramId", 42L));
        verify(mcp, never()).call(eq("createCreditRequest"), anyMap());
    }

    @Test void unlinkedAccountCannotStartDraft() throws Exception {
        when(mcp.call(eq("getMyCreditRequests"), anyMap())).thenThrow(new McpClient.ToolError("Associez votre compte depuis Angular"));
        assertTrue(bot.message(42, "Je veux un prêt de 15000 MAD sur 12 mois").contains("Associez"));
        bot.message(42, "Je confirme");
        verify(mcp, never()).call(eq("createCreditRequest"), anyMap());
    }

    @Test void ambiguousInputsAndDifferentUsersNeverConfirmAnotherDraft() throws Exception {
        assertTrue(bot.message(42, "Je veux un crédit de 15000 ou 20000 sur 12 mois").contains("montant"));
        bot.message(42, "Je confirme");
        bot.message(42, "15000 MAD");
        bot.message(99, "Je confirme");
        verify(mcp, never()).call(eq("createCreditRequest"), anyMap());
        bot.message(42, "Je confirme");
        verify(mcp, times(1)).call(eq("createCreditRequest"), anyMap());
    }
}
