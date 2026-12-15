package com.example.openapi;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import org.hamcrest.Matchers;
import org.hamcrest.text.MatchesPattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNotNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CatalogController.class)
class CatalogControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void postValidItemReturnsCreatedAndLocationHeader() throws Exception {
        var request = objectMapper.writeValueAsString(
                new CreateItemRequest("sku", "name", BigDecimal.TEN)
        );
        mockMvc.perform(post("/api/v1/catalog/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", MatchesPattern.matchesPattern("/api/v1/catalog/items/\\d")))
                .andExpect(jsonPath("$.sku").value("sku"))
                .andExpect(jsonPath("$.name").value("name"))
                .andExpect(jsonPath("$.price").value(Matchers.hasToString("10")));
    }

    @Test
    void getMissingItemReturns404ProblemDetail() throws Exception {
        int id = 999;
        mockMvc.perform(get("/api/v1/catalog/items/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("404"))
                .andExpect(jsonPath("$.title").value("item not found"))
                .andExpect(jsonPath("$.detail").value("Catalog item not found: "  + id));
    }

    @Test
    void deleteItemReturns204NoContent() throws Exception {
        var postRequest = objectMapper.writeValueAsString(
                new CreateItemRequest("sku", "name", BigDecimal.TEN)
        );
        String response = mockMvc.perform(post("/api/v1/catalog/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(postRequest))
                .andReturn()
                .getResponse()
                .getContentAsString();
        Integer id = JsonPath.parse(response).read("$.id");

        mockMvc.perform(delete("/api/v1/catalog/items/" + id)
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteNonExistingItemReturns404NotFound() throws Exception {
        int id = 777;
        mockMvc.perform(delete("/api/v1/catalog/items/" + id)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("404"))
                .andExpect(jsonPath("$.title").value("item not found"))
                .andExpect(jsonPath("$.detail").value("Catalog item not found: " + id));
    }
}
