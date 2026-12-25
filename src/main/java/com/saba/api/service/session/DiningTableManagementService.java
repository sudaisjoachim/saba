package com.saba.api.service.session;

import com.saba.api.audit.AuditContextSetter;
import com.saba.api.domain.entity.DiningTable;
import com.saba.api.domain.entity.Restaurant;
import com.saba.api.dto.request.UpsertDiningTableRequest;
import com.saba.api.dto.response.DiningTableResponse;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.InvalidStateTransitionException;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.repository.DiningTableRepository;
import com.saba.api.repository.RestaurantRepository;
import com.saba.api.security.RestaurantRoleAuthorizer;
import com.saba.api.security.StaffRole;
import com.saba.api.security.TableQrCredentialService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class DiningTableManagementService {

    private final RestaurantRepository restaurantRepository;
    private final DiningTableRepository diningTableRepository;
    private final RestaurantRoleAuthorizer roleAuthorizer;
    private final AuditContextSetter auditContextSetter;
    private final TableQrCredentialService tableQrCredentialService;

    public DiningTableManagementService(
            RestaurantRepository restaurantRepository,
            DiningTableRepository diningTableRepository,
            RestaurantRoleAuthorizer roleAuthorizer,
            AuditContextSetter auditContextSetter,
            TableQrCredentialService tableQrCredentialService
    ) {
        this.restaurantRepository = restaurantRepository;
        this.diningTableRepository = diningTableRepository;
        this.roleAuthorizer = roleAuthorizer;
        this.auditContextSetter = auditContextSetter;
        this.tableQrCredentialService = tableQrCredentialService;
    }

    @Transactional(readOnly = true)
    public List<DiningTableResponse> list(UUID restaurantId) {
        roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        requireRestaurant(restaurantId);
        return diningTableRepository.findByRestaurantIdOrderByTableNumberAsc(restaurantId).stream()
                .map(this::toResponse).toList();
    }

    @Transactional
    public DiningTableResponse create(UUID restaurantId, UpsertDiningTableRequest request, String requestId) {
        String actorId = roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        requireRestaurant(restaurantId);
        auditContextSetter.setActor("STAFF", actorId, requestId);
        DiningTable table = new DiningTable(restaurantId, request.tableNumber().trim(), request.seats());
        try {
            DiningTable saved = diningTableRepository.saveAndFlush(table);
            tableQrCredentialService.createNextCredential(saved);
            diningTableRepository.saveAndFlush(saved);
            return toResponse(saved);
        } catch (DataIntegrityViolationException exception) {
            throw new InvalidStateTransitionException("A table with this number already exists.");
        }
    }

    @Transactional
    public DiningTableResponse update(UUID restaurantId, UUID tableId, UpsertDiningTableRequest request, String requestId) {
        String actorId = roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        requireRestaurant(restaurantId);
        auditContextSetter.setActor("STAFF", actorId, requestId);
        DiningTable table = diningTableRepository.findByIdAndRestaurantIdForUpdate(tableId, restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.TABLE_NOT_FOUND.name(), "Table was not found."));
        table.update(request.tableNumber().trim(), request.seats(), request.active());
        try {
            return toResponse(diningTableRepository.saveAndFlush(table));
        } catch (DataIntegrityViolationException exception) {
            throw new InvalidStateTransitionException("A table with this number already exists.");
        }
    }

    private void requireRestaurant(UUID restaurantId) {
        restaurantRepository.findById(restaurantId)
                .filter(Restaurant::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(ApiErrorCode.RESTAURANT_NOT_FOUND.name(), "Restaurant was not found."));
    }

    private DiningTableResponse toResponse(DiningTable table) {
        return new DiningTableResponse(
                table.getId(), table.getRestaurantId(), table.getTableNumber(), table.getSeats(),
                table.isActive(), table.getQrTokenVersion(), table.getQrTokenHash() != null,
                table.getCreatedAt(), table.getUpdatedAt()
        );
    }
}

