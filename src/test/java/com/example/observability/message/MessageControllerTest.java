package com.example.observability.message;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MessageController.class)// unit
class MessageControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MessageService service;

    @Test
    void acceptsSimpleJson() throws Exception {
        when(service.create(new MessageRequest("привет")))
                .thenReturn(new MessageResponse(1L, "привет", Instant.parse("2026-01-01T00:00:00Z")));

        mockMvc.perform(post("/api/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"привет\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.text").value("привет"));
    }

    @Test
    void rejectsBlankTextInRussian() throws Exception {
        mockMvc.perform(post("/api/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Поле text не должно быть пустым"));
    }

    @Test
    void returnsLocalized404() throws Exception {
        when(service.findById(42L)).thenThrow(new MessageNotFoundException(42L));

        mockMvc.perform(get("/api/messages/42"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error")
                        .value("Сообщение с идентификатором 42 не найдено"));
    }

    @Test
    void returnsMessageForBrokenJson() throws Exception {
        mockMvc.perform(post("/api/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error")
                        .value("Некорректный JSON или отсутствует тело запроса"));
    }

    @Test
    void returnsMessageForWrongIdType() throws Exception {
        mockMvc.perform(get("/api/messages/не-число"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error")
                        .value("Идентификатор сообщения должен быть целым числом"));
    }

    @Test
    void returnsMessageForUnsupportedMethod() throws Exception {
        mockMvc.perform(put("/api/messages/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error")
                        .value("HTTP-метод PUT не поддерживается для этого адреса"));
    }

    @Test
    void returnsMessageForUnsupportedContentType() throws Exception {
        mockMvc.perform(post("/api/messages")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("привет"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error")
                        .value("Поддерживается только Content-Type: application/json"));
    }

    @Test
    void returnsMessageForUnknownAddress() throws Exception {
        mockMvc.perform(get("/неизвестный-адрес"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Запрошенный адрес не найден"));
    }

    @Test
    void returnsMessageForUnexpectedError() throws Exception {
        when(service.findAll()).thenThrow(new IllegalStateException("тестовая ошибка"));

        mockMvc.perform(get("/api/messages"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Внутренняя ошибка сервера"));
    }
}
