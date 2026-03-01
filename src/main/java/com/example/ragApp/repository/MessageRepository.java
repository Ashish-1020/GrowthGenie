package com.example.ragApp.repository;

import com.example.ragApp.data.Message;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface MessageRepository
        extends JpaRepository<Message, String> {

    List<Message> findByConversationIdOrderByTimestampAsc(UUID conversationId);
    List<Message> findTop6ByConversationIdOrderByTimestampDesc(UUID conversationId);

}
