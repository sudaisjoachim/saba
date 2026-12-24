package com.saba.api.service.session;

import com.saba.api.audit.AuditContextSetter;
import com.saba.api.domain.entity.DiningTable;
import com.saba.api.dto.response.TableQrCredentialResponse;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.repository.DiningTableRepository;
import com.saba.api.security.RestaurantRoleAuthorizer;
import com.saba.api.security.StaffRole;
import com.saba.api.security.TableQrCredentialService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class DiningTableQrService {

    private final DiningTableRepository diningTableRepository;
    private final TableQrCredentialService tableQrCredentialService;
    private final RestaurantRoleAuthorizer roleAuthorizer;
    private final AuditContextSetter auditContextSetter;

    public DiningTableQrService(
            DiningTableRepository diningTableRepository,
            TableQrCredentialService tableQrCredentialService,
            RestaurantRoleAuthorizer roleAuthorizer,
            AuditContextSetter auditContextSetter
    ) {
        this.diningTableRepository = diningTableRepository;
        this.tableQrCredentialService = tableQrCredentialService;
        this.roleAuthorizer = roleAuthorizer;
        this.auditContextSetter = auditContextSetter;
    }

    @Transactional
    public TableQrCredentialResponse rotate(UUID restaurantId, UUID tableId, String requestId) {
        String actorId = roleAuthorizer.require(restaurantId, StaffRole.MANAGER);
        DiningTable table = diningTableRepository.findByIdAndRestaurantIdForUpdate(tableId, restaurantId)
                .filter(DiningTable::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.TABLE_NOT_FOUND.name(), "Table was not found."
                ));
        auditContextSetter.setActor("STAFF", actorId, requestId);
        String token = tableQrCredentialService.createNextCredential(table);
        DiningTable saved = diningTableRepository.saveAndFlush(table);
        return new TableQrCredentialResponse(restaurantId, tableId, saved.getQrTokenVersion(), token, Instant.now());
    }
}

