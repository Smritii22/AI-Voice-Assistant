package com.example.voiceassistant.persistence;

import com.example.voiceassistant.domain.Conversation;
import com.example.voiceassistant.domain.Message;
import java.util.List;
import java.util.Optional;

/**
 * Storage boundary for conversations and messages. The MVP uses an in-memory
 * implementation; Phase 5 adds a SQLite one without changing any caller.
 */
public interface ConversationRepository {

    Conversation createConversation(String title);

    Optional<Conversation> findConversation(String id);

    void saveMessage(Message message);

    /** Messages of a conversation, oldest first. */
    List<Message> findMessages(String conversationId);
}
