package com.example.ragApp.dto;

public record ChatRequest(
        String userId,
        String conversationId,
        String message,
        String language
) {}

