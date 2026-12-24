package com.saba.api.security;

import com.saba.api.domain.entity.TableSession;
import com.saba.api.domain.entity.DiningTable;
import com.saba.api.exception.ApiErrorCode;
import com.saba.api.exception.InvalidGuestCredentialException;
import com.saba.api.exception.ResourceNotFoundException;
import com.saba.api.repository.DiningTableRepository;
import com.saba.api.repository.TableSessionRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class GuestTableAccessService {

    private final TableSessionRepository tableSessionRepository;
    private final DiningTableRepository diningTableRepository;
    private final TableQrCredentialService tableQrCredentialService;

    public GuestTableAccessService(
            TableSessionRepository tableSessionRepository,
            DiningTableRepository diningTableRepository,
            TableQrCredentialService tableQrCredentialService
    ) {
        this.tableSessionRepository = tableSessionRepository;
        this.diningTableRepository = diningTableRepository;
        this.tableQrCredentialService = tableQrCredentialService;
    }

    public TableSession requireSessionAccess(UUID sessionId, String tableToken) {
        DiningTable authorizedTable = requireCredentialTable(tableToken);
        TableSession session = tableSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ApiErrorCode.SESSION_NOT_FOUND.name(), "Session was not found."
                ));
        requireSessionBoundToTable(session, authorizedTable);
        return session;
    }

    public void requireTableAccess(UUID restaurantId, UUID tableId, String tableToken) {
        DiningTable authorizedTable = requireCredentialTable(tableToken);
        if (!authorizedTable.getId().equals(tableId) || !authorizedTable.getRestaurantId().equals(restaurantId)) {
            throw new InvalidGuestCredentialException();
        }
    }

    public void requireSessionAccess(TableSession session, String tableToken) {
        requireSessionBoundToTable(session, requireCredentialTable(tableToken));
    }

    public DiningTable requireValidTableToken(String tableToken) {
        return requireCredentialTable(tableToken);
    }

    private DiningTable requireCredentialTable(String tableToken) {
        DiningTable table = diningTableRepository.findByQrTokenHash(tableQrCredentialService.verifierFor(tableToken))
                .filter(DiningTable::isActive)
                .orElseThrow(InvalidGuestCredentialException::new);
        tableQrCredentialService.requireValid(table, tableToken);
        return table;
    }

    private void requireSessionBoundToTable(TableSession session, DiningTable table) {
        if (!session.getTableId().equals(table.getId())
                || !session.getRestaurantId().equals(table.getRestaurantId())) {
            throw new InvalidGuestCredentialException();
        }
    }
}

