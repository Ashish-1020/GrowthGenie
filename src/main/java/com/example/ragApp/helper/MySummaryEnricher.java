package com.example.ragApp.helper;

import org.springframework.ai.document.Document;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.transformer.SummaryMetadataEnricher;
import org.springframework.stereotype.Component;

import java.util.List;


@Component
public class MySummaryEnricher {

    private final ChatModel chatModel;

    public MySummaryEnricher(ChatModel chatModel) {
        this.chatModel = chatModel;
    }

    public List<Document> enrich(List<Document> documents) {

        SummaryMetadataEnricher enricher =
                new SummaryMetadataEnricher(
                        chatModel,
                        List.of(
                                SummaryMetadataEnricher.SummaryType.PREVIOUS,
                                SummaryMetadataEnricher.SummaryType.CURRENT,
                                SummaryMetadataEnricher.SummaryType.NEXT
                        )
                );

        return enricher.apply(documents);
    }
}
