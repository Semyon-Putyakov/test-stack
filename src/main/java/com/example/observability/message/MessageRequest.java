package com.example.observability.message;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MessageRequest(
        @NotBlank(message = "Поле text не должно быть пустым")
        @Size(max = 200, message = "Поле text должно содержать не более 200 символов")
        String text
) {
}
