package com.example.ragApp.helper;

import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class MyTokenTextSplitter {

    public List<Document> splitDocuments(List<Document> documents) {

        TokenTextSplitter splitter = new TokenTextSplitter();

        return ensureMetadata(splitter.apply(documents));
    }
    public List<Document> splitCustomized(List<Document> documents) {
        TokenTextSplitter splitter =
                new TokenTextSplitter(800, 400, 10, 5000, true, List.of(',', '?'));

        return ensureMetadata(splitter.apply(documents));
    }

    private List<Document> ensureMetadata(List<Document> docs) {

        return docs.stream()
                .map(doc -> {
                    Map<String, Object> metadata =
                            doc.getMetadata() != null
                                    ? new HashMap<>(doc.getMetadata())
                                    : new HashMap<>();
                    if (metadata.isEmpty()) {
                        metadata.put("source", "msme2.pdf");
                    }
                    return Document.builder()
                            .text(doc.getText())
                            .metadata(metadata)
                            .build();
                })
                .toList();
    }

}
