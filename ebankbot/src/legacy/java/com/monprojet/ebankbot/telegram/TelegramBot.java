package com.monprojet.ebankbot.telegram;
// Archive non compilee : le canal Telegram actif est le service credittelegram.

import com.monprojet.ebankbot.agents.EbankAIAgent;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="legacy.external-bots.enabled",havingValue="true")
public class TelegramBot extends TelegramLongPollingBot {
    @Value("${telegram.token}")
    private String telegramBotToken;

    @Value("${telegram.username:EBankBot}")
    private String telegramBotUsername;

    private EbankAIAgent aiAgent;

    public TelegramBot(EbankAIAgent aiAgent) {
        this.aiAgent = aiAgent;
    }

    @Override
    public String getBotUsername() {
        return telegramBotUsername;
    }

    @Override
    public String getBotToken() {
        return telegramBotToken;
    }

    @PostConstruct
    public void registerTelegramBot() {
        try {
            TelegramBotsApi api = new TelegramBotsApi(DefaultBotSession.class);
            api.registerBot(this);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onUpdateReceived(Update update) {
        // Vérification de la présence d'un message texte
        if (update.hasMessage() && update.getMessage().hasText()) {
            String userQuery = update.getMessage().getText();
            Long chatId = update.getMessage().getChatId();

            // Identifiant de conversation unique basé sur l'ID du chat Telegram
            String conversationId = "telegram-" + chatId;

            // Appel à ton agent IA bancaire
            String responseText = aiAgent.chat(userQuery, conversationId);

            // Préparation et envoi de la réponse à l'utilisateur
            SendMessage message = new SendMessage();
            message.setChatId(chatId.toString());
            message.setText(responseText);

            try {
                execute(message);
            } catch (TelegramApiException e) {
                e.printStackTrace();
            }
        }
    }
}
