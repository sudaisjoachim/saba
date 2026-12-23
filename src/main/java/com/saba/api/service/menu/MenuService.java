package com.saba.api.service.menu;

import com.saba.api.dto.response.MenuResponse;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.mapper.MenuMapper;
import com.saba.api.repository.MenuCategoryRepository;
import com.saba.api.repository.RestaurantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class MenuService {

    private final RestaurantRepository restaurantRepository;
    private final MenuCategoryRepository menuCategoryRepository;
    private final MenuMapper menuMapper;

    public MenuService(
            RestaurantRepository restaurantRepository,
            MenuCategoryRepository menuCategoryRepository,
            MenuMapper menuMapper
    ) {
        this.restaurantRepository = restaurantRepository;
        this.menuCategoryRepository = menuCategoryRepository;
        this.menuMapper = menuMapper;
    }

    @Transactional(readOnly = true)
    public MenuResponse getMenu(UUID restaurantId) {
        String currencyCode = restaurantRepository.findById(restaurantId)
                .map(restaurant -> restaurant.getCurrencyCode())
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.RESTAURANT_NOT_FOUND.name(),
                        "Restaurant was not found."
                ));

        var categories = menuCategoryRepository
                .findDistinctByRestaurantIdAndActiveTrueOrderBySortOrderAscIdAsc(restaurantId);

        return new MenuResponse(
                restaurantId,
                currencyCode,
                menuMapper.toCategoryResponses(categories)
        );
    }
}
