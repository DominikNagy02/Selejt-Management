package hu.unideb.inf.backend.service.audit;

import hu.unideb.inf.backend.model.entity.AuditEventEntity;
import hu.unideb.inf.backend.model.entity.LotEntity;
import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.model.entity.StockMovementEntity;
import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.AuditEventRepository;
import hu.unideb.inf.backend.repository.StockMovementRepository;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.backend.service.masterdata.PageMapper;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.enums.MovementType;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class AuditService {

    private static final Comparator<StockMovementEntity> MOVEMENT_NEWEST_FIRST = Comparator
            .comparing(StockMovementEntity::getCreatedAt, Comparator.reverseOrder())
            .thenComparing(StockMovementEntity::getId, Comparator.nullsLast(Comparator.reverseOrder()));

    private static final Comparator<AuditEventEntity> EVENT_NEWEST_FIRST = Comparator
            .comparing(AuditEventEntity::getCreatedAt, Comparator.reverseOrder())
            .thenComparing(AuditEventEntity::getId, Comparator.nullsLast(Comparator.reverseOrder()));

    private final StockMovementRepository stockMovementRepository;
    private final AuditEventRepository auditEventRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public AuditService(
            StockMovementRepository stockMovementRepository,
            AuditEventRepository auditEventRepository,
            UserRepository userRepository,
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
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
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
                entityType.trim().toUpperCase(Locale.ROOT),
                entityId,
                action.trim(),
                normalizeOptionalText(details),
                performedBy
        );
        event.setCreatedAt(Instant.now(clock));
        return auditEventRepository.saveAndFlush(event);
    }

    public PageResponse<AuditLogResponse> findMovements(
            MovementType movementType,
            Long productId,
            Long lotId,
            Long shelfId,
            Long taskId,
            Long performedBy,
            Instant from,
            Instant to,
            Pageable pageable
    ) {
        List<StockMovementEntity> filtered = queryMovements(
                movementType,
                productId,
                lotId,
                shelfId,
                taskId,
                performedBy,
                from,
                to
        );
        Map<Long, String> usernames = loadUsernames(
                filtered.stream().map(StockMovementEntity::getPerformedBy).toList()
        );
        List<AuditLogResponse> responses = filtered.stream()
                .map(movement -> toResponse(movement, usernames.get(movement.getPerformedBy())))
                .toList();
        return PageMapper.paginate(responses, pageable);
    }

    public List<StockMovementEntity> queryMovements(
            MovementType movementType,
            Long productId,
            Long lotId,
            Long shelfId,
            Long taskId,
            Long performedBy,
            Instant from,
            Instant to
    ) {
        validateTimeRange(from, to);
        List<StockMovementEntity> candidates = fetchMovementCandidates(movementType, from, to);
        return candidates.stream()
                .filter(m -> movementType == null || m.getMovementType() == movementType)
                .filter(m -> productId == null || m.getLot().getProduct().getId().equals(productId))
                .filter(m -> lotId == null || m.getLot().getId().equals(lotId))
                .filter(m -> shelfId == null || matchesShelf(m, shelfId))
                .filter(m -> taskId == null || (m.getTask() != null && m.getTask().getId().equals(taskId)))
                .filter(m -> performedBy == null || Objects.equals(m.getPerformedBy(), performedBy))
                .filter(m -> from == null || !m.getCreatedAt().isBefore(from))
                .filter(m -> to == null || !m.getCreatedAt().isAfter(to))
                .sorted(MOVEMENT_NEWEST_FIRST)
                .toList();
    }

    public PageResponse<AuditEventResponse> findEvents(
            String entityType,
            Long entityId,
            Long performedBy,
            Instant from,
            Instant to,
            Pageable pageable
    ) {
        validateTimeRange(from, to);
        String normalizedType = normalizeOptionalText(entityType);
        String upperType = normalizedType != null ? normalizedType.toUpperCase(Locale.ROOT) : null;
        List<AuditEventEntity> matched = fetchEventCandidates(upperType, entityId).stream()
                .filter(e -> upperType == null || e.getEntityType().equalsIgnoreCase(upperType))
                .filter(e -> entityId == null || Objects.equals(e.getEntityId(), entityId))
                .filter(e -> performedBy == null || Objects.equals(e.getPerformedBy(), performedBy))
                .filter(e -> from == null || !e.getCreatedAt().isBefore(from))
                .filter(e -> to == null || !e.getCreatedAt().isAfter(to))
                .sorted(EVENT_NEWEST_FIRST)
                .toList();
        Map<Long, String> usernames = loadUsernames(
                matched.stream().map(AuditEventEntity::getPerformedBy).toList()
        );
        List<AuditEventResponse> responses = matched.stream()
                .map(e -> new AuditEventResponse(
                        e.getId(),
                        e.getEntityType(),
                        e.getEntityId(),
                        e.getAction(),
                        e.getDetails(),
                        e.getPerformedBy(),
                        usernames.get(e.getPerformedBy()),
                        e.getCreatedAt()
                ))
                .toList();
        return PageMapper.paginate(responses, pageable);
    }

    public AuditLogResponse toResponse(StockMovementEntity movement, String username) {
        LotEntity lot = movement.getLot();
        ProductEntity product = lot.getProduct();
        ShelfEntity fromShelf = movement.getFromShelf();
        ShelfEntity toShelf = movement.getToShelf();
        return new AuditLogResponse(
                movement.getId(),
                movement.getMovementType(),
                product.getId(),
                product.getSku(),
                product.getName(),
                movement.getInventoryItem() != null ? movement.getInventoryItem().getId() : null,
                fromShelf != null ? fromShelf.getId() : null,
                fromShelf != null ? fromShelf.getCode() : null,
                movement.getFromTierLevel(),
                toShelf != null ? toShelf.getId() : null,
                toShelf != null ? toShelf.getCode() : null,
                movement.getToTierLevel(),
                movement.getQuantity(),
                movement.getReason(),
                movement.getTask() != null ? movement.getTask().getId() : null,
                movement.getPerformedBy(),
                username,
                movement.getCreatedAt()
        );
    }

    public Map<Long, String> loadUsernames(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> uniqueIds = new HashSet<>();
        for (Long id : userIds) {
            if (id != null) {
                uniqueIds.add(id);
            }
        }
        if (uniqueIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> result = new HashMap<>();
        for (UserEntity user : userRepository.findAllById(uniqueIds)) {
            result.put(user.getId(), user.getUsername());
        }
        return result;
    }

    private List<StockMovementEntity> fetchMovementCandidates(MovementType movementType, Instant from, Instant to) {
        if (movementType != null && from != null && to != null) {
            return stockMovementRepository.findByMovementTypeAndCreatedAtBetween(movementType, from, to);
        }
        if (from != null && to != null) {
            return stockMovementRepository.findByCreatedAtBetween(from, to);
        }
        if (movementType != null) {
            return stockMovementRepository.findByMovementType(movementType);
        }
        return stockMovementRepository.findAll();
    }

    private List<AuditEventEntity> fetchEventCandidates(String entityType, Long entityId) {
        if (entityType != null && entityId != null) {
            return auditEventRepository.findByEntityTypeAndEntityId(entityType, entityId);
        }
        if (entityType != null) {
            return auditEventRepository.findByEntityType(entityType);
        }
        return auditEventRepository.findAll();
    }

    private boolean matchesShelf(StockMovementEntity movement, Long shelfId) {
        boolean fromMatch = movement.getFromShelf() != null && movement.getFromShelf().getId().equals(shelfId);
        boolean toMatch = movement.getToShelf() != null && movement.getToShelf().getId().equals(shelfId);
        return fromMatch || toMatch;
    }

    private void validateTimeRange(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("A kezdő időpont (from) nem lehet későbbi a záró időpontnál (to).");
        }
    }

    private Long resolveMovementActor(Long performedBy) {
        if (performedBy != null) {
            return performedBy;
        }
        return userRepository.findAll(PageRequest.of(0, 1, Sort.by(Sort.Direction.ASC, "id")))
                .stream()
                .findFirst()
                .map(UserEntity::getId)
                .orElseThrow(() -> new IllegalStateException("Nem található felhasználó a készletmozgás naplózásához."));
    }

    private String normalizeOptionalText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
