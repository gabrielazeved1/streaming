package com.streaming.playback.internal;

import jakarta.validation.constraints.NotNull;

// sem @PositiveOrZero: a posição negativa é regra de negócio (rn13) e responde 422, não 400
record SaveProgressRequest(@NotNull(message = "Informe a posição.") Integer positionSeconds) {
}
