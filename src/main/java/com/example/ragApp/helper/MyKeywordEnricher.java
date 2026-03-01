package com.example.ragApp.helper;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.model.transformer.KeywordMetadataEnricher;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class MyKeywordEnricher {

    private ChatModel chatModel;

    public MyKeywordEnricher(ChatModel chatModel) {
        this.chatModel = chatModel;
    }

    public List<Document> enrichDocuments(List<Document> documents) {

        KeywordMetadataEnricher enricher =
                KeywordMetadataEnricher.builder(chatModel)
                        .keywordCount(5)
                        .build();

        return enricher.apply(documents);
    }
}

