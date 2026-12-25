package com.saba.api.service.receipt;

import com.saba.api.audit.AuditContextSetter;
import com.saba.api.domain.entity.Restaurant;
import com.saba.api.domain.entity.RestaurantReceiptSettings;
import com.saba.api.dto.request.UpdateReceiptSettingsRequest;
import com.saba.api.dto.response.ReceiptSettingsResponse;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.InvalidReceiptSettingsException;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.repository.RestaurantReceiptSettingsRepository;
import com.saba.api.repository.RestaurantRepository;
import com.saba.api.security.RestaurantRoleAuthorizer;
import com.saba.api.security.StaffRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.UUID;

@Service
public class ReceiptSettingsService {

    private final RestaurantRepository restaurantRepository;
    private final RestaurantReceiptSettingsRepository settingsRepository;
    private final RestaurantRoleAuthorizer roleAuthorizer;
    private final AuditContextSetter auditContextSetter;

    public ReceiptSettingsService(
            RestaurantRepository restaurantRepository,
            RestaurantReceiptSettingsRepository settingsRepository,
            RestaurantRoleAuthorizer roleAuthorizer,
            AuditContextSetter auditContextSetter
    ) {
        this.restaurantRepository = restaurantRepository;
        this.settingsRepository = settingsRepository;
        this.roleAuthorizer = roleAuthorizer;
        this.auditContextSetter = auditContextSetter;
    }

    @Transactional(readOnly = true)
    public ReceiptSettingsResponse getSettings(UUID restaurantId) {
        roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        requireActiveRestaurant(restaurantId, false);
        RestaurantReceiptSettings settings = settingsRepository.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.RECEIPT_SETTINGS_NOT_FOUND.name(),
                        "Receipt settings were not found."
                ));
        return toResponse(settings);
    }

    @Transactional
    public ReceiptSettingsResponse putSettings(UUID restaurantId, UpdateReceiptSettingsRequest request) {
        String actorId = roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        auditContextSetter.setActor("STAFF", actorId, null);
        requireActiveRestaurant(restaurantId, true);
        String legalName = request.legalName().trim();
        String taxIdentifierLabel = normalizeOptional(request.taxIdentifierLabel());
        String taxIdentifier = normalizeOptional(request.taxIdentifier());
        if ((taxIdentifierLabel == null) != (taxIdentifier == null)) {
            throw new InvalidReceiptSettingsException(
                    "taxIdentifierLabel and taxIdentifier must either both be provided or both be omitted."
            );
        }

        String logoUrl = normalizeOptional(request.logoUrl());
        String website = normalizeOptional(request.website());
        validateHttpsUrl(logoUrl, "logoUrl");
        validateHttpsUrl(website, "website");

        RestaurantReceiptSettings settings = settingsRepository.findById(restaurantId)
                .orElseGet(() -> new RestaurantReceiptSettings(
                        restaurantId,
                        legalName,
                        normalizeOptional(request.displayName()),
                        logoUrl,
                        taxIdentifierLabel,
                        taxIdentifier,
                        normalizeOptional(request.addressText()),
                        normalizeOptional(request.phone()),
                        normalizeOptional(request.email()),
                        website,
                        normalizeOptional(request.headerText()),
                        normalizeOptional(request.footerText())
                ));
        settings.update(
                legalName,
                normalizeOptional(request.displayName()),
                logoUrl,
                taxIdentifierLabel,
                taxIdentifier,
                normalizeOptional(request.addressText()),
                normalizeOptional(request.phone()),
                normalizeOptional(request.email()),
                website,
                normalizeOptional(request.headerText()),
                normalizeOptional(request.footerText())
        );
        return toResponse(settingsRepository.saveAndFlush(settings));
    }

    private void requireActiveRestaurant(UUID restaurantId, boolean forUpdate) {
        var restaurant = forUpdate
                ? restaurantRepository.findByIdForUpdate(restaurantId)
                : restaurantRepository.findById(restaurantId);
        restaurant
                .filter(Restaurant::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.RESTAURANT_NOT_FOUND.name(),
                        "Restaurant was not found."
                ));
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private void validateHttpsUrl(String value, String fieldName) {
        if (value == null) {
            return;
        }
        try {
            URI uri = new URI(value);
            if (!uri.isAbsolute()
                    || !"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getUserInfo() != null) {
                throw new InvalidReceiptSettingsException(fieldName + " must be an absolute HTTPS URL.");
            }
        } catch (URISyntaxException exception) {
            throw new InvalidReceiptSettingsException(fieldName + " must be a valid HTTPS URL.");
        }
    }

    private ReceiptSettingsResponse toResponse(RestaurantReceiptSettings settings) {
        return new ReceiptSettingsResponse(
                settings.getRestaurantId(),
                settings.getLegalName(),
                settings.getDisplayName(),
                settings.getLogoUrl(),
                settings.getTaxIdentifierLabel(),
                settings.getTaxIdentifier(),
                settings.getAddressText(),
                settings.getPhone(),
                settings.getEmail(),
                settings.getWebsite(),
                settings.getHeaderText(),
                settings.getFooterText(),
                settings.getCreatedAt(),
                settings.getUpdatedAt()
        );
    }
}

