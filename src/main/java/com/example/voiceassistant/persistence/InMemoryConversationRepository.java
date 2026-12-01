package com.example.voiceassistant.persistence;

import com.example.voiceassistant.domain.Conversation;
import com.example.voiceassistant.domain.Message;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Thread-safe, non-persistent repository. Data is lost when the app closes. */
public class InMemoryConversationRepository implements ConversationRepository {

    private final Map<String, Conversation> conversations = new ConcurrentHashMap<>();
    private final Map<String, List<Message>> messages = new ConcurrentHashMap<>();

    @Override
    public Conversation createConversation(String title) {
        Conversation conversation = Conversation.create(title);
        conversations.put(conversation.id(), conversation);
        messages.put(conversation.id(), new CopyOnWriteArrayList<>());
        return conversation;
    }

    @Override
    public Optional<Conversation> findConversation(String id) {
        return Optional.ofNullable(conversations.get(id));
    }

    @Override
    public void saveMessage(Message message) {
        List<Message> list = messages.get(message.conversationId());
        if (list == null) {
            throw new IllegalArgumentException("Unknown conversation: " + message.conversationId());
        }
        list.add(message);
        conversations.computeIfPresent(message.conversationId(), (id, c) -> c.touch());
    }

    @Override
    public List<Message> findMessages(String conversationId) {
        return List.copyOf(messages.getOrDefault(conversationId, List.of()));
    }
}
