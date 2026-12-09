package com.example.slice;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OrderController.class)
class OrderControllerSliceTest {

    public static final String EMAIL = "alice@example.com";
    public static final String PAID_STATUS = "PAID";
    public static final String EMAIL_PARAM = "email";
    public static final String STATUS_PARAM = "status";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void getOrdersReturnsBadRequestWhenEmailIsBlank() throws Exception {
        mockMvc.perform(get("/orders").param(EMAIL_PARAM, "   "))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(orderService);
    }

    @Test
    void getOrdersReturnsOkWithMatchingOrders() throws Exception {
        when(orderService.findOrders(EMAIL, PAID_STATUS))
                .thenAnswer(invocation -> {
                    String mail = invocation.getArgument(0);
                    String status = invocation.getArgument(1);
                    return List.of(new Order(mail, BigDecimal.ONE, status));
                });
        mockMvc.perform(get("/orders")
                        .param(EMAIL_PARAM, EMAIL)
                        .param(STATUS_PARAM, PAID_STATUS))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON_VALUE))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].customerEmail").value(EMAIL))
                .andExpect(jsonPath("$[0].status").value(PAID_STATUS))
                .andExpect(jsonPath("$[0].amount").value(BigDecimal.ONE));
    }

    @Test
    void postOrderReturnsCreatedWithSavedOrder() throws Exception {
        when(orderService.createOrder(any(CreateOrderRequest.class)))
                .thenAnswer(invocation -> new Order(EMAIL, BigDecimal.ONE, "NEW"));
        String requestBody = objectMapper.writeValueAsString(new CreateOrderRequest(EMAIL, BigDecimal.ONE, ""));
        mockMvc.perform(post("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON_VALUE))
                .andExpect(jsonPath("customerEmail").value(EMAIL))
                .andExpect(jsonPath("status").value("NEW"))
                .andExpect(jsonPath("amount").value(BigDecimal.ONE));
    }
}
