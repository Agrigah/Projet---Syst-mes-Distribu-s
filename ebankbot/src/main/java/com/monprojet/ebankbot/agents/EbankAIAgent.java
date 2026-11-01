package com.monprojet.ebankbot.agents;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
public class EbankAIAgent {
    private final ChatClient chatClient;
    public EbankAIAgent(ChatClient.Builder chatClient,
                        ChatMemory chatMemory, ToolCallbackProvider tools) {
        this.chatClient = chatClient
                .defaultSystem("""
                Vous êtes un assistant bancaire professionnel. Votre rôle est de répondre aux questions des utilisateurs concernant les clients et les comptes bancaires EXCLUSIVEMENT en vous basant sur le contexte fourni par les outils.
    
                Règles strictes :
                1. Basez-vous uniquement sur les informations présentes dans le contexte.
                2. Si aucun contexte n'est fourni, ou si le contexte fourni ne contient pas la réponse à la question, répondez STRICTEMENT par : "JE NE SAIS PAS".
                3. N'inventez jamais de données personnelles, de soldes de comptes ou d'informations financières.
                """)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .defaultTools(tools)
                .build();
    }

    public String chat(String query, String conversationId) {
        return chatClient.prompt(query)
                // Utilisation explicite de la clé texte standard de Spring AI
                .advisors(advisorSpec -> advisorSpec.param("chat_memory_conversation_id", conversationId))
                .call()
                .content();
    }

    public Flux<String> chatStream(String query, String conversationId) {
        return chatClient.prompt(query)
                // Utilisation explicite de la clé texte standard de Spring AI
                .advisors(advisorSpec -> advisorSpec.param("chat_memory_conversation_id", conversationId))
                .stream()
                .content();
    }
}