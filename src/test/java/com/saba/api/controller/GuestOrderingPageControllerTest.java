package com.saba.api.controller;

import com.saba.api.security.ApiSecurityErrorWriter;
import com.saba.api.security.LocalSecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(GuestOrderingPageController.class)
@ActiveProfiles("local")
@Import({LocalSecurityConfig.class, ApiSecurityErrorWriter.class})
class GuestOrderingPageControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rendersTheGuestOrderingFlowForTheQrTable() throws Exception {
        mockMvc.perform(get("/order/4f30b365-a6a2-4c33-9ef7-011f4aa842a9/9ef4f7d8-3d3f-4d16-b801-d3dca1fbc8a7/12"))
                .andExpect(status().isOk())
                .andExpect(view().name("guest-ordering"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-table-number=\"12\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("How many guests?")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Enter a menu item number")));
    }

    @Test
    void servesTheOrderingScriptWithoutStaffAuthentication() throws Exception {
        mockMvc.perform(get("/guest-ordering/ordering.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("X-Table-Token")));
    }
}