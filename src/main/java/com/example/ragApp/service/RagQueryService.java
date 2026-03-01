package com.example.ragApp.service;

import com.example.ragApp.dto.BusinessQueryRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;



@Service
public class RagQueryService {

    private static final Logger logger =
            LoggerFactory.getLogger(RagQueryService.class);

    private final ChatClient chatClient;

    public RagQueryService(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    public String processBusinessQuery(BusinessQueryRequest request) {

        try {

            String query = String.format(
                    "%s: " +"Answer it using this user profile and %s language "+
                            "Name: %s, Legal Structure: %s, Category: %s, Industry: %s, Product: %s, " +
                            "Location: %s, %s, Stage: %s, Turnover: %s, Employees: %s.  ",
                    request.question(),
                    request.language(),
                    request.businessName(),
                    request.legalStructure(),
                    request.primaryBusinessCategory(),
                    request.industrySector(),
                    request.productCategory(),
                    request.city(),
                    request.state(),
                    request.businessStage(),
                    request.annualTurnover(),
                    request.employees()
            );

            String systemPrompt = """
                    You are an Indian MSME Business Consultant with 25 year of experience in advising manufacturing and trading on government schemes on national and state level.

                    Based on the user profile in the query Provide a brief,insightful,crisp suitable and structured advisory on the government schemes applicable for the user profile in the query:
                    """;



            String response = chatClient.prompt()
                    .system(systemPrompt)
                    .user(query)
                    .call()
                    .content();



            return response;

        } catch (Exception e) {

            return "Internal error occurred: " + e.getMessage();
        }
    }
}





