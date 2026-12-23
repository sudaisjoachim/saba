package com.saba.api.service.session;

import com.saba.api.audit.AuditContextSetter;
import com.saba.api.domain.entity.DiningTable;
import com.saba.api.domain.entity.Restaurant;
import com.saba.api.domain.entity.TableSession;
import com.saba.api.dto.request.OpenTableSessionRequest;
import com.saba.api.dto.response.TableSessionResponse;
import com.saba.api.exception.ActiveSessionConflictException;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.repository.DiningTableRepository;
import com.saba.api.repository.RestaurantRepository;
import com.saba.api.repository.TableSessionRepository;
import com.saba.api.service.hours.OperatingHoursService;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class TableSessionService {

    private static final String ACTIVE_SESSION_CONSTRAINT = "uq_active_session_per_table";

    private final RestaurantRepository restaurantRepository;
    private final DiningTableRepository diningTableRepository;
    private final TableSessionRepository tableSessionRepository;
    private final AuditContextSetter auditContextSetter;
    private final OperatingHoursService operatingHoursService;

    public TableSessionService(
            RestaurantRepository restaurantRepository,
            DiningTableRepository diningTableRepository,
            TableSessionRepository tableSessionRepository,
            AuditContextSetter auditContextSetter,
            OperatingHoursService operatingHoursService
    ) {
        this.restaurantRepository = restaurantRepository;
        this.diningTableRepository = diningTableRepository;
        this.tableSessionRepository = tableSessionRepository;
        this.auditContextSetter = auditContextSetter;
        this.operatingHoursService = operatingHoursService;
    }

    @Transactional
    public TableSessionResponse openSession(
            UUID restaurantId,
            UUID tableId,
            OpenTableSessionRequest request,
            String requestId
    ) {
        var restaurant = restaurantRepository.findById(restaurantId)
                .filter(Restaurant::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.RESTAURANT_NOT_FOUND.name(),
                        "Restaurant was not found."
                ));

        var diningTable = diningTableRepository.findByIdAndRestaurantId(tableId, restaurantId)
                .filter(DiningTable::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.TABLE_NOT_FOUND.name(),
                        "Table was not found."
                ));

        operatingHoursService.assertRestaurantOpen(restaurantId);
        auditContextSetter.setActor("GUEST", null, requestId);
        TableSession session = new TableSession(
                restaurant.getId(),
                diningTable.getId(),
                request.guestCount(),
                restaurant.getDefaultTaxRate(),
                Instant.now()
        );

        try {
            return toResponse(tableSessionRepository.saveAndFlush(session));
        } catch (DataIntegrityViolationException exception) {
            if (violatesActiveSessionConstraint(exception)) {
                throw new ActiveSessionConflictException();
            }
            throw exception;
        }
    }

    private boolean violatesActiveSessionConstraint(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && ACTIVE_SESSION_CONSTRAINT.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }

    private TableSessionResponse toResponse(TableSession session) {
        return new TableSessionResponse(
                session.getId(),
                session.getRestaurantId(),
                session.getTableId(),
                session.getStatus().name(),
                session.getGuestCount(),
                session.getTaxRate(),
                session.getOpenedAt()
        );
    }
}
