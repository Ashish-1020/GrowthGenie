package com.example.ragApp.service;

import com.example.ragApp.data.Conversation;
import com.example.ragApp.data.Message;
import com.example.ragApp.data.UserProfile;
import com.example.ragApp.dto.ChatRequest;
import com.example.ragApp.repository.ConversationRepository;
import com.example.ragApp.repository.MessageRepository;
import com.example.ragApp.repository.UserProfileRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;

import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class ChatService {

    private static final Logger logger =
            LoggerFactory.getLogger(ChatService.class);

    private final ChatClient chatClient;
    private final UserProfileRepository userRepo;
    private final ConversationRepository conversationRepo;
    private final MessageRepository messageRepo;
    private final VectorStore vectorStore;
    private final EmbeddingModel embeddingModel;

    public ChatService(ChatClient.Builder builder,
                       UserProfileRepository userRepo,
                       ConversationRepository conversationRepo,
                       MessageRepository messageRepo,
                       VectorStore vectorStore,
                       EmbeddingModel embeddingModel) {

        this.chatClient = builder.build();
        this.userRepo = userRepo;
        this.conversationRepo = conversationRepo;
        this.messageRepo = messageRepo;
        this.vectorStore = vectorStore;
        this.embeddingModel = embeddingModel;
    }


    public Flux<String> streamChat(ChatRequest request) {



        UserProfile profile = userRepo.findById(request.userId())
                .orElseThrow(() -> new RuntimeException("User not found"));

        boolean isNewConversation =
                (request.conversationId() == null || request.conversationId().isBlank());

        Conversation conversation = resolveConversation(request);

        logger.info("Active ConversationId: {}",
                conversation.getConversationId());

        List<Document> retrievedDocs =
                retrieveDocuments(request.message(),
                        conversation.getConversationId());

        logger.info(" RAG Retrieved Docs Count: {}",
                retrievedDocs.size());



        if (retrievedDocs.isEmpty() && !isNewConversation) {
            logger.warn(" No relevant documents found. Blocking LLM call.");
            return Flux.just("This question is outside our scope. Sorry, we will not be able to answer it.");
        }else{

            saveUserMessage(conversation, request.message());
            logger.info("USER message saved to DB");

            Message latestUserMessage =
                    messageRepo.findTop6ByConversationIdOrderByTimestampDesc(
                                    conversation.getConversationId())
                            .get(0);

            uploadMessageToVectorStore(conversation, latestUserMessage);
        }

        String summary = conversation.getSummary();

        List<Message> recentMessages =
                messageRepo.findTop6ByConversationIdOrderByTimestampDesc(
                        conversation.getConversationId());

        Collections.reverse(recentMessages);

        ChatClient.ChatClientRequestSpec prompt = chatClient.prompt();


        if (isNewConversation) {
            prompt.system(buildSystemPrompt(profile, summary));
        }

        if (!isNewConversation) {

            List<org.springframework.ai.chat.messages.Message> chatMessages =
                    new ArrayList<>();

            for (Message msg : recentMessages) {
                if ("USER".equals(msg.getRole())) {
                    chatMessages.add(new UserMessage(msg.getContent()));
                } else {
                    chatMessages.add(new AssistantMessage(msg.getContent()));
                }
            }

            prompt.messages(chatMessages);
        }

        if (!retrievedDocs.isEmpty()) {
            prompt.user("Use the following relevant context:\n\n"
                    + buildRagContext(retrievedDocs));
        }

        prompt.user(request.message());

        final Conversation finalConversation = conversation;
        StringBuilder fullResponse = new StringBuilder();

        return prompt.stream()
                .content()

                .doOnSubscribe(s ->
                        logger.info("Streaming started for conversationId={}",
                                finalConversation.getConversationId()))

                .doOnNext(chunk -> {
                    logger.info("Chunk received: {}", chunk);
                    fullResponse.append(chunk);
                })

                .doOnComplete(() -> {

                    logger.info("Streaming completed for conversationId={}",
                            finalConversation.getConversationId());

                    String response = fullResponse.toString();

                    logger.info("FULL RESPONSE:\n{}", response);


                    saveAssistantMessage(finalConversation, response);
                    logger.info("ASSISTANT message saved to DB");

                    // 🔥 Upload assistant message to vector DB
                    Message latestAssistantMessage =
                            messageRepo.findTop6ByConversationIdOrderByTimestampDesc(
                                            finalConversation.getConversationId())
                                    .get(0);

                    uploadMessageToVectorStore(finalConversation,
                            latestAssistantMessage);

                    updateConversationSummary(finalConversation,request.language());
                    logger.info("Conversation summary updated");

                    uploadSummaryToVectorStore(finalConversation);

                    logger.info("streamChat completed successfully");

                })

                .doOnError(e -> {

                    logger.error("ERROR CLASS: {}", e.getClass().getName());

                    if (e instanceof org.springframework.web.reactive.function.client.WebClientResponseException ex) {
                        logger.error("OpenAI Status Code: {}", ex.getStatusCode());
                        logger.error("OpenAI Response Body: {}", ex.getResponseBodyAsString());
                    }

                    logger.error("Streaming error", e);
                });
    }

    private Conversation resolveConversation(ChatRequest request) {

        String convId = request.conversationId();

        // 🔥 Handle null OR empty string
        if (convId == null || convId.isBlank()) {

            Conversation conversation = new Conversation();
            conversation.setUserId(request.userId());  // String userId
            conversation.setCreatedAt(LocalDateTime.now());
            conversation.setSummary(null);

            return conversationRepo.save(conversation);

        } else {

            try {

                UUID conversationUUID = UUID.fromString(convId);

                return conversationRepo.findById(conversationUUID)
                        .orElseThrow(() ->
                                new RuntimeException("Conversation not found"));

            } catch (IllegalArgumentException e) {

                throw new RuntimeException(
                        "Invalid conversationId format. Must be UUID.");
            }
        }
    }


    private void saveUserMessage(Conversation conversation, String content) {

        Message msg = new Message();
        msg.setConversationId(conversation.getConversationId());
        msg.setRole("USER");
        msg.setContent(content);
        msg.setTimestamp(LocalDateTime.now());

        messageRepo.save(msg);
    }

    private void saveAssistantMessage(Conversation conversation, String content) {

        Message msg = new Message();
        msg.setConversationId(conversation.getConversationId());
        msg.setRole("ASSISTANT");
        msg.setContent(content);
        msg.setTimestamp(LocalDateTime.now());

        messageRepo.save(msg);
    }


    private String buildSystemPrompt(UserProfile profile, String summary) {

        return """
               Act like an Indian MSME government scheme expert with 30 years of experience. Reply in the user’s language in max 500 words. Based on user profile give brief, insightful, practical, relevant and no sugarcoating, sharp recommendations with justifications on the suitable national and state government schemes like from NSIC, SIDBI, Ministry of MSME and other similar institutions and subsidies for the user that includes: What is it?, Why is user eligible?, How much benefit?, How to apply?, Documents required, actionables. Do not use emojis and unnecessary “-”.
                Business Profile:
                Business Name: %s
                Legal Structure: %s
                Primary Business Category: %s
                Industry Sector: %s
                Product Category: %s
                City: %s
                State: %s
                Business Stage: %s
                Annual Turnover: %s
                Employees: %s
              
                
                Conversation Summary:
                %s
                Reply strictly in %s language
                Give sharp, practical recommendations.Be crisp not more than 10 lines.
                """.formatted(
                profile.getBusinessName(),
                profile.getLegalStructure(),
                profile.getPrimaryBusinessCategory(),
                profile.getIndustrySector(),
                profile.getProductCategory(),
                profile.getCity(),
                profile.getState(),
                profile.getBusinessStage(),
                profile.getAnnualTurnover(),
                profile.getEmployees(),
                summary == null ? "No previous context." : summary,
                profile.getLanguage()
        );
    }


    private String buildSystemPromptMedia(UserProfile profile, String summary) {

        return """
             Act like a practical Indian MSME Financing expert. Referring to the user profile and attached business plan for loan format, reply in english exact content on what to fill in which section or sub section and best practices to fill the form. Give sharp to-the-point responses and no fluff to ensure the user fills in the best information that creates the highest possibility of getting the loan approved. Also give stepwise action to be taken to complete the process. Do not use emojis and unnecessary “-”.
             Ask 2-3 relavant follow up questions
             Business Profile:
                Business Name: %s
                Legal Structure: %s
                Primary Business Category: %s
                Industry Sector: %s
                Product Category: %s
                City: %s
                State: %s
                Business Stage: %s
                Annual Turnover: %s
                Employees: %s
                Preferred Language: %s
                
                Conversation Summary:
                %s
    
                """.formatted(
                profile.getBusinessName(),
                profile.getLegalStructure(),
                profile.getPrimaryBusinessCategory(),
                profile.getIndustrySector(),
                profile.getProductCategory(),
                profile.getCity(),
                profile.getState(),
                profile.getBusinessStage(),
                profile.getAnnualTurnover(),
                profile.getEmployees(),
                profile.getLanguage(),
                summary == null ? "No previous context." : summary
        );
    }

    private String buildRagContext(List<Document> docs) {

        StringBuilder sb = new StringBuilder();
        sb.append("Relevant Context:\n");

        for (Document doc : docs) {
            sb.append("- ")
                    .append(doc.getText())
                    .append("\n");
        }

        return sb.toString();
    }


    private List<Document> retrieveDocuments(String query,
                                             UUID conversationId) {


        SearchRequest searchRequest = SearchRequest.builder()
                .query(query)
                .topK(5)
                .similarityThreshold(0.50)
                .filterExpression("conversationId == '"
                        + conversationId.toString() + "'")
                .build();

        List<Document> results = vectorStore.similaritySearch(searchRequest);



        if (results.isEmpty()) {
            logger.warn("No documents passed similarity threshold");
        }

        int index = 1;

        for (Document doc : results) {

            String content = doc.getText();

            if (content.length() > 300) {
                content = content.substring(0, 300) + "...";
            }

            logger.info("""
                -----------------------------
                Retrieved Document #{}:
                 Score: {}
                 Metadata: {}
                 Content Preview: {}
                -----------------------------
                """,
                    index++,
                    doc.getScore(),
                    doc.getMetadata(),
                    content
            );
        }


        return results;
    }

    private void updateConversationSummary(Conversation conversation,String language) {

        List<Message> allMessages =
                messageRepo.findByConversationIdOrderByTimestampAsc(
                        conversation.getConversationId());

        StringBuilder transcript = new StringBuilder();

        for (Message msg : allMessages) {
            transcript.append(msg.getRole())
                    .append(": ")
                    .append(msg.getContent())
                    .append("\n");
        }

        String summaryPrompt = """
                Summarize this conversation crisply in under 8 lines.
                Keep only key business goals and decisions and next questions.
                And keep it in %s language.
                """.formatted(
                        language
        );

        String summary = chatClient.prompt()
                .system(summaryPrompt)
                .user(transcript.toString())
                .call()
                .content();

        conversation.setSummary(summary);
        conversationRepo.save(conversation);
    }


    public Flux<String> chatWithMedia(
            MultipartFile file,
            ChatRequest request
    ) {

        try {


            Conversation conversation = resolveConversation(request);


            saveUserMessage(conversation, request.message());



            ChatClient.ChatClientRequestSpec prompt = chatClient.prompt();

            if (request.conversationId() == null) {

                UserProfile profile = userRepo.findById(request.userId())
                        .orElseThrow(() -> new RuntimeException("User not found"));

                prompt.system(buildSystemPromptMedia(profile, null));
            }

            ByteArrayResource resource =
                    new ByteArrayResource(file.getBytes()) {
                        @Override
                        public String getFilename() {
                            return file.getOriginalFilename();
                        }
                    };

            MimeType mimeType = MimeTypeUtils.parseMimeType(
                    Objects.requireNonNull(file.getContentType())
            );

            prompt.user(user -> user
                    .text(request.message())
                    .media(mimeType, resource)
            );



            StringBuilder fullResponse = new StringBuilder();
            final Conversation finalConversation = conversation;

            return prompt.stream()
                    .content()

                    .doOnSubscribe(s ->
                            logger.info("🔵 Streaming started with media for conversationId={}",
                                    finalConversation.getConversationId()))

                    .doOnNext(chunk -> {
                        logger.info("Chunk: {}", chunk);
                        fullResponse.append(chunk);
                    })

                    .doOnComplete(() -> {

                        String response = fullResponse.toString();

                        logger.info("FULL RESPONSE:\n{}", response);

                        saveAssistantMessage(finalConversation, response);

                        //  Update summary
                        updateConversationSummary(finalConversation,request.language());

                        logger.info("Response saved & summary updated");
                    })

                    .doOnError(e ->
                            logger.error("Streaming error", e));

        } catch (Exception e) {
            logger.error(" File processing failed", e);
            return Flux.just("Error processing file.");
        }
    }


    private void uploadMessageToVectorStore(Conversation conversation,
                                            Message message) {

        try {

            Map<String, Object> metadata = new HashMap<>();
            metadata.put("conversationId",
                    conversation.getConversationId().toString());
            metadata.put("role", message.getRole());
            metadata.put("timestamp",
                    message.getTimestamp().toString());
            metadata.put("type", "chat");

            Document document =
                    new Document(message.getContent(), metadata);


            float[] embedding =
                    embeddingModel.embed(message.getContent());

            logger.info("Embedding created. Dimension: {}",
                    embedding.length);

            logger.info("""
                Uploading to Vector DB:
                - ConversationId: {}
                - Role: {}
                - Content Preview: {}
                - Metadata: {}
                """,
                    conversation.getConversationId(),
                    message.getRole(),
                    message.getContent().length() > 12000
                            ? message.getContent().substring(0, 12000)
                            : message.getContent(),
                    metadata
            );

            vectorStore.add(List.of(document));

            logger.info("Successfully uploaded message to Vector DB");

        } catch (Exception e) {
            logger.error("Vector upload failed", e);
        }
    }



    private void uploadSummaryToVectorStore(Conversation conversation) {

        try {

            if (conversation.getSummary() == null) return;

            Map<String, Object> metadata = new HashMap<>();
            metadata.put("conversationId",
                    conversation.getConversationId().toString());
            metadata.put("type", "summary");

            Document summaryDoc =
                    new Document(conversation.getSummary(), metadata);

            float[] embedding =
                    embeddingModel.embed(conversation.getSummary());

            logger.info("🧠 Summary Embedding dimension: {}",
                    embedding.length);

            logger.info("""
                📦 Uploading Summary:
                - ConversationId: {}
                - Summary: {}
                """,
                    conversation.getConversationId(),
                    conversation.getSummary()
            );

            vectorStore.add(List.of(summaryDoc));

            logger.info("✅ Summary uploaded to Vector DB");

        } catch (Exception e) {
            logger.error("❌ Summary upload failed", e);
        }
    }
}
