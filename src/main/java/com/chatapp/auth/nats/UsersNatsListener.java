package com.chatapp.auth.nats;

import com.chatapp.auth.user.User;
import com.chatapp.auth.user.UserDto;
import com.chatapp.auth.user.UserService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.nats.client.Connection;
import io.nats.client.Dispatcher;
import io.nats.client.Message;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Contrato NATS "crudo" (JSON plano, sin envelopes de ningún framework) para que `chat`
 * (Node/NestJS) valide y enriquezca participantes sin acoplarse a Spring:
 *  - users.findById   {"id": 1}      -> {"id":1,"name":"..."} | null
 *  - users.findByIds  [1,2,3]        -> [{"id":1,"name":"..."}, ...]  (ids no encontrados se omiten)
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class UsersNatsListener {

    private final Connection natsConnection;
    private final UserService userService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @PostConstruct
    public void subscribe() {
        Dispatcher dispatcher = natsConnection.createDispatcher(this::handleMessage);
        dispatcher.subscribe("users.findById");
        dispatcher.subscribe("users.findByIds");
    }

    private void handleMessage(Message msg) {
        try {
            byte[] reply = switch (msg.getSubject()) {
                case "users.findById" -> handleFindById(msg.getData());
                case "users.findByIds" -> handleFindByIds(msg.getData());
                default -> null;
            };
            if (reply != null && msg.getReplyTo() != null) {
                natsConnection.publish(msg.getReplyTo(), reply);
            }
        } catch (Exception e) {
            log.error("Error procesando mensaje NATS en subject {}", msg.getSubject(), e);
        }
    }

    private byte[] handleFindById(byte[] data) throws Exception {
        JsonNode node = objectMapper.readTree(data);
        Long id = node.get("id").asLong();
        UserDto dto = userService.findById(id).map(this::toDto).orElse(null);
        return objectMapper.writeValueAsBytes(dto);
    }

    private byte[] handleFindByIds(byte[] data) throws Exception {
        List<Long> ids = objectMapper.readValue(data, new TypeReference<List<Long>>() {
        });
        List<UserDto> dtos = userService.findByIds(ids).stream()
            .map(this::toDto)
            .toList();
        return objectMapper.writeValueAsBytes(dtos);
    }

    private UserDto toDto(User user) {
        return new UserDto(user.getId(), user.getName());
    }
}
