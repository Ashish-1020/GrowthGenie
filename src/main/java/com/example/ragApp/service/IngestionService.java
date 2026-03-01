package com.example.ragApp.service;

import com.example.ragApp.helper.MyKeywordEnricher;
import com.example.ragApp.helper.MyPagePdfDocumentReader;
import com.example.ragApp.helper.MySummaryEnricher;
import com.example.ragApp.helper.MyTokenTextSplitter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class IngestionService {

    private static final Logger logger =
            LoggerFactory.getLogger(IngestionService.class);

    private final MyPagePdfDocumentReader pdfReader;
    private final MyTokenTextSplitter splitter;
    private final MyKeywordEnricher keywordEnricher;
    private final MySummaryEnricher summaryEnricher;
    private final VectorStore vectorStore;

    public IngestionService(
            MyPagePdfDocumentReader pdfReader,
            MyTokenTextSplitter splitter,
            MyKeywordEnricher keywordEnricher,
            MySummaryEnricher summaryEnricher,
            VectorStore vectorStore) {

        this.pdfReader = pdfReader;
        this.splitter = splitter;
        this.keywordEnricher = keywordEnricher;
        this.summaryEnricher = summaryEnricher;
        this.vectorStore = vectorStore;
    }

    public String ingest() {

        try {
            List<Document> docs =
                    pdfReader.getDocsFromPdf("classpath:/msme2.pdf");


            List<Document> chunks =
                    splitter.splitCustomized(docs);


           chunks = keywordEnricher.enrichDocuments(chunks);
           logger.info(" Keyword enrichment complete.");

            chunks = summaryEnricher.enrich(chunks);
            logger.info(" Summary enrichment complete.");

            vectorStore.add(chunks);


            return "PDF ingested successfully";

        } catch (Exception e) {
            return "Error: " + e.getMessage();
        }
    }
}
