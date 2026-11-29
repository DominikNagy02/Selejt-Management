package hu.unideb.inf.backend.service.audit;

import hu.unideb.inf.backend.model.entity.AuditEventEntity;
import hu.unideb.inf.backend.model.entity.StockMovementEntity;
import hu.unideb.inf.backend.repository.AuditEventRepository;
import hu.unideb.inf.backend.repository.StockMovementRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class AuditService {

    private final StockMovementRepository stockMovementRepository;
    private final AuditEventRepository auditEventRepository;
    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    public AuditService(
            StockMovementRepository stockMovementRepository,
            AuditEventRepository auditEventRepository,
            JdbcTemplate jdbcTemplate,
            Clock clock
    ) {
        this.stockMovementRepository = Objects.requireNonNull(
                stockMovementRepository,
                "stockMovementRepository must not be null"
        );
        this.auditEventRepository = Objects.requireNonNull(
                auditEventRepository,
                "auditEventRepository must not be null"
        );
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Transactional
    public StockMovementEntity recordMovement(StockMovementCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        Objects.requireNonNull(command.movementType(), "movementType must not be null");
        Objects.requireNonNull(command.lot(), "lot must not be null");
        if (command.quantity() <= 0) {
            throw new IllegalArgumentException("A készletmozgás mennyiségének pozitívnak kell lennie.");
        }

        Long actorId = resolveMovementActor(command.performedBy());
        StockMovementEntity entity = new StockMovementEntity(
                command.movementType(),
                command.lot(),
                command.inventoryItem(),
                command.fromShelf(),
                command.fromTierLevel(),
                command.toShelf(),
                command.toTierLevel(),
                command.quantity(),
                normalizeOptionalText(command.reason()),
                command.task(),
                command.deliveryOrder(),
                actorId
        );
        entity.setCreatedAt(Instant.now(clock));
        return stockMovementRepository.saveAndFlush(entity);
    }

    @Transactional
    public AuditEventEntity recordEvent(
            String entityType,
            Long entityId,
            String action,
            String details,
            Long performedBy
    ) {
        Objects.requireNonNull(entityType, "entityType must not be null");
        Objects.requireNonNull(action, "action must not be null");

        AuditEventEntity event = new AuditEventEntity(
                entityType.trim(),
                entityId,
                action.trim(),
                normalizeOptionalText(details),
                performedBy
        );
        event.setCreatedAt(Instant.now(clock));
        return auditEventRepository.saveAndFlush(event);
    }

    private Long resolveMovementActor(Long performedBy) {
        if (performedBy != null) {
            return performedBy;
        }
        Long fallbackId = jdbcTemplate.queryForObject("SELECT MIN(id) FROM users", Long.class);
        if (fallbackId == null) {
            throw new IllegalStateException("Nem található felhasználó a készletmozgás naplózásához.");
        }
        return fallbackId;
    }

    private String normalizeOptionalText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
