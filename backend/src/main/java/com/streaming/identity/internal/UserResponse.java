package com.streaming.identity.internal;

record UserResponse(Long id, String name, String email, String role) {

    static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole().name());
    }
}
