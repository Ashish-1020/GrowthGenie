package com.example.ragApp.controller;



import com.example.ragApp.dto.ChatRequest;
import com.example.ragApp.dto.ChatResponse;
import com.example.ragApp.repository.ConversationRepository;
import com.example.ragApp.repository.MessageRepository;
import com.example.ragApp.repository.UserProfileRepository;
import com.example.ragApp.service.ChatService;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.util.UUID;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;
    private final VectorStore vectorStore;
    private final EmbeddingModel embeddingModel;



    public ChatController(ChatService chatService, VectorStore vectorStore, EmbeddingModel embeddingModel) {
        this.chatService = chatService;
        this.vectorStore = vectorStore;
        this.embeddingModel = embeddingModel;
    }


    @PostMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamChat(
            @RequestBody ChatRequest request) {
        return chatService.streamChat(request);
    }
    @PostMapping(value = "/chat-with-file",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Flux<String> chatWithFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam("userId") String userId,
            @RequestParam(value = "conversationId", required = false) String conversationId,
            @RequestParam("message") String message,
            @RequestParam(value = "language", required = false) String language
    ) {

        ChatRequest request = new ChatRequest(
                userId,
                conversationId,
                message,
                language
        );

        return chatService.chatWithMedia(file, request);
    }



}

