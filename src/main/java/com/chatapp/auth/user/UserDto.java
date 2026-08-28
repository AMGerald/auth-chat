package com.chatapp.auth.user;

/** Contrato JSON plano expuesto por NATS (users.findById / users.findByIds) a `chat`. */
public record UserDto(Long id, String name) {
}
