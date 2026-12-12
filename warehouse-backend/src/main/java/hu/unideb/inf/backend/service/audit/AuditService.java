package hu.unideb.inf.backend.service.audit;

import hu.unideb.inf.backend.model.entity.AuditEventEntity;
import hu.unideb.inf.backend.model.entity.LotEntity;
import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.model.entity.StockMovementEntity;
import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.AuditEventRepository;
import hu.unideb.inf.backend.repository.StockMovementRepository;
import hu.unideb.inf.backend.repository.StockMovementRepository.MovementTypeAggregate;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.backend.service.masterdata.PageMapper;
import hu.unideb.inf.core.dto.AuditEventResponse;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.enums.MovementType;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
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

    private static final Sort DEFAULT_NEWEST_FIRST = Sort.by(
            Sort.Order.desc("createdAt"),
            Sort.Order.desc("id")
    );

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
        Long actorId = Objects.requireNonNull(command.performedBy(), "performedBy must not be null");
        if (command.quantity() <= 0) {
            throw new IllegalArgumentException("A készletmozgás mennyiségének pozitívnak kell lennie.");
        }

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
        validateTimeRange(from, to);
        Specification<StockMovementEntity> spec = buildMovementSpecification(
                movementType,
                productId,
                lotId,
                shelfId,
                taskId,
                performedBy,
                from,
                to
        );
        if (pageable != null && pageable.isPaged()) {
            Page<StockMovementEntity> page = stockMovementRepository.findAll(
                    spec,
                    withDefaultSort(pageable, DEFAULT_NEWEST_FIRST)
            );
            Map<Long, String> usernames = loadUsernames(
                    page.getContent().stream().map(StockMovementEntity::getPerformedBy).toList()
            );
            return PageMapper.fromPage(page.map(movement -> toResponse(movement, usernames.get(movement.getPerformedBy()))));
        }

        List<StockMovementEntity> matched = stockMovementRepository.findAll(spec, DEFAULT_NEWEST_FIRST);
        Map<Long, String> usernames = loadUsernames(
                matched.stream().map(StockMovementEntity::getPerformedBy).toList()
        );
        List<AuditLogResponse> responses = matched.stream()
                .map(movement -> toResponse(movement, usernames.get(movement.getPerformedBy())))
                .toList();
        return PageMapper.paginate(responses, pageable);
    }

    public List<MovementTypeAggregate> aggregateMovements(
            MovementType movementType,
            Long productId,
            Instant from,
            Instant to
    ) {
        validateTimeRange(from, to);
        return stockMovementRepository.aggregateByMovementType(movementType, productId, from, to);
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
        Specification<AuditEventEntity> spec = buildEventSpecification(
                upperType,
                entityId,
                performedBy,
                from,
                to
        );

        if (pageable != null && pageable.isPaged()) {
            Page<AuditEventEntity> page = auditEventRepository.findAll(
                    spec,
                    withDefaultSort(pageable, DEFAULT_NEWEST_FIRST)
            );
            Map<Long, String> usernames = loadUsernames(
                    page.getContent().stream().map(AuditEventEntity::getPerformedBy).toList()
            );
            return PageMapper.fromPage(page.map(event -> toEventResponse(event, usernames.get(event.getPerformedBy()))));
        }

        List<AuditEventEntity> matched = auditEventRepository.findAll(spec, DEFAULT_NEWEST_FIRST);
        Map<Long, String> usernames = loadUsernames(
                matched.stream().map(AuditEventEntity::getPerformedBy).toList()
        );
        List<AuditEventResponse> responses = matched.stream()
                .map(event -> toEventResponse(event, usernames.get(event.getPerformedBy())))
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

    private Specification<StockMovementEntity> buildMovementSpecification(
            MovementType movementType,
            Long productId,
            Long lotId,
            Long shelfId,
            Long taskId,
            Long performedBy,
            Instant from,
            Instant to
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (movementType != null) {
                predicates.add(cb.equal(root.get("movementType"), movementType));
            }
            if (productId != null) {
                predicates.add(cb.equal(root.get("lot").get("product").get("id"), productId));
            }
            if (lotId != null) {
                predicates.add(cb.equal(root.get("lot").get("id"), lotId));
            }
            if (shelfId != null) {
                Join<StockMovementEntity, ShelfEntity> fromJoin = root.join("fromShelf", JoinType.LEFT);
                Join<StockMovementEntity, ShelfEntity> toJoin = root.join("toShelf", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.equal(fromJoin.get("id"), shelfId),
                        cb.equal(toJoin.get("id"), shelfId)
                ));
            }
            if (taskId != null) {
                predicates.add(cb.equal(root.get("task").get("id"), taskId));
            }
            if (performedBy != null) {
                predicates.add(cb.equal(root.get("performedBy"), performedBy));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Specification<AuditEventEntity> buildEventSpecification(
            String upperEntityType,
            Long entityId,
            Long performedBy,
            Instant from,
            Instant to
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (upperEntityType != null) {
                predicates.add(cb.equal(cb.upper(root.get("entityType")), upperEntityType));
            }
            if (entityId != null) {
                predicates.add(cb.equal(root.get("entityId"), entityId));
            }
            if (performedBy != null) {
                predicates.add(cb.equal(root.get("performedBy"), performedBy));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private AuditEventResponse toEventResponse(AuditEventEntity event, String username) {
        return new AuditEventResponse(
                event.getId(),
                event.getEntityType(),
                event.getEntityId(),
                event.getAction(),
                event.getDetails(),
                event.getPerformedBy(),
                username,
                event.getCreatedAt()
        );
    }

    private Pageable withDefaultSort(Pageable pageable, Sort defaultSort) {
        return pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), defaultSort);
    }

    private void validateTimeRange(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("A kezdő időpont (from) nem lehet későbbi a záró időpontnál (to).");
        }
    }

    private String normalizeOptionalText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
