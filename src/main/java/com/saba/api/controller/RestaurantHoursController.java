package com.saba.api.controller;

import com.saba.api.dto.request.CalendarExceptionRequest;
import com.saba.api.dto.request.UpdateOperatingHoursRequest;
import com.saba.api.dto.response.CalendarExceptionResponse;
import com.saba.api.dto.response.OperatingHoursIntervalResponse;
import com.saba.api.dto.response.RestaurantHoursResponse;
import com.saba.api.service.hours.OperatingHoursService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/restaurants/{restaurantId}/hours")
public class RestaurantHoursController {

    private final OperatingHoursService operatingHoursService;

    public RestaurantHoursController(OperatingHoursService operatingHoursService) {
        this.operatingHoursService = operatingHoursService;
    }

    @GetMapping
    public RestaurantHoursResponse getHours(@PathVariable UUID restaurantId) {
        return operatingHoursService.getHours(restaurantId);
    }

    @PutMapping
    public List<OperatingHoursIntervalResponse> replaceWeeklyHours(
            @PathVariable UUID restaurantId,
            @Valid @RequestBody UpdateOperatingHoursRequest request
    ) {
        return operatingHoursService.replaceWeeklyHours(restaurantId, request);
    }

    @PostMapping("/exceptions")
    public ResponseEntity<CalendarExceptionResponse> addException(
            @PathVariable UUID restaurantId,
            @Valid @RequestBody CalendarExceptionRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(operatingHoursService.addException(restaurantId, request));
    }

    @DeleteMapping("/exceptions/{exceptionDate}")
    public ResponseEntity<Void> deleteException(
            @PathVariable UUID restaurantId,
            @PathVariable LocalDate exceptionDate
    ) {
        operatingHoursService.deleteException(restaurantId, exceptionDate);
        return ResponseEntity.noContent().build();
    }
}

