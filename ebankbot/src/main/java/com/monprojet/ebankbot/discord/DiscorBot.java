package com.monprojet.ebankbot.discord;

import com.monprojet.ebankbot.agents.EbankAIAgent;
import com.zgamelogic.discord.annotations.DiscordController;
import com.zgamelogic.discord.annotations.DiscordMapping;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;


@DiscordController
public class DiscorBot {
    private EbankAIAgent ebankAIAgent;

    public DiscorBot(EbankAIAgent ebankAIAgent) {
        this.ebankAIAgent = ebankAIAgent;
    }

    @DiscordMapping
    public void perform(MessageReceivedEvent event) {
        if (event.getAuthor().isBot()) return;
        String query = event.getMessage().getContentRaw();
        if (query == null || query.isBlank()) return;
        String conversationId = "discord-" + event.getAuthor().getId();
        String response = ebankAIAgent.chat(query, conversationId);
        // Discord limite à 2000 caractères par message
        if (response.length() > 2000) {
            response = response.substring(0, 1997) + "...";
        }
        event.getChannel().sendMessage(response).queue();
    }
}