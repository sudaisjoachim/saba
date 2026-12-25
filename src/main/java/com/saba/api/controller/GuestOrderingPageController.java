package com.saba.api.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

@Controller
public class GuestOrderingPageController {

    @GetMapping("/order/{restaurantId}/{tableId}/{tableNumber}")
    public String orderingPage(
            @PathVariable UUID restaurantId,
            @PathVariable UUID tableId,
            @PathVariable String tableNumber,
            Model model
    ) {
        model.addAttribute("restaurantId", restaurantId);
        model.addAttribute("tableId", tableId);
        model.addAttribute("tableNumber", tableNumber);
        return "guest-ordering";
    }
}