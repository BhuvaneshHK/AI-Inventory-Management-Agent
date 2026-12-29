package com.inventory.backend.controller;

import com.inventory.backend.model.ReorderSuggestion;
import com.inventory.backend.service.AiServiceClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReorderControllerTest {

    private AiServiceClient aiClient;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        // The AI client is mocked, so these tests never need the Python service running.
        aiClient = mock(AiServiceClient.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new ReorderController(aiClient)).build();
    }

    @Test
    void returnsSuggestionsAsJson() throws Exception {
        when(aiClient.getReorderSuggestions(null, true)).thenReturn(List.of(
                new ReorderSuggestion("2024-01-01", "S001", "P0001", "Toys", 100, 80.0, 1.25, true, 140)));

        mockMvc.perform(get("/api/reorder-suggestions").param("onlyFlagged", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].storeId").value("S001"))
                .andExpect(jsonPath("$[0].reorderSuggested").value(true))
                .andExpect(jsonPath("$[0].suggestedReorderQty").value(140));
    }

    @Test
    void passesTheStoreFilterToTheAiClient() throws Exception {
        when(aiClient.getReorderSuggestions("S002", false)).thenReturn(List.of());

        mockMvc.perform(get("/api/reorder-suggestions").param("storeId", "S002"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void returns502WhenTheAiServiceIsDown() throws Exception {
        when(aiClient.getReorderSuggestions(null, false))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI service is unavailable"));

        mockMvc.perform(get("/api/reorder-suggestions"))
                .andExpect(status().isBadGateway());
    }
}
