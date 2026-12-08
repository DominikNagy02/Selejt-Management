package hu.unideb.inf.backend.service.task;

import hu.unideb.inf.backend.model.entity.DeliveryOrderEntity;
import hu.unideb.inf.backend.model.entity.DeliveryOrderLineEntity;
import hu.unideb.inf.backend.model.entity.LotEntity;
import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.StockReservationEntity;
import hu.unideb.inf.backend.model.entity.TaskEntity;
import hu.unideb.inf.backend.model.entity.TaskLineEntity;
import hu.unideb.inf.backend.repository.DeliveryOrderLineRepository;
import hu.unideb.inf.backend.repository.DeliveryOrderRepository;
import hu.unideb.inf.backend.repository.LotRepository;
import hu.unideb.inf.backend.repository.ProductRepository;
import hu.unideb.inf.backend.repository.StockReservationRepository;
import hu.unideb.inf.backend.repository.TaskRepository;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.backend.service.masterdata.PageMapper;
import hu.unideb.inf.backend.service.reservation.StockReservationService;
import hu.unideb.inf.core.dto.DeliveryOrderCreateRequest;
import hu.unideb.inf.core.dto.DeliveryOrderItemRequest;
import hu.unideb.inf.core.dto.DeliveryOrderItemResponse;
import hu.unideb.inf.core.dto.DeliveryOrderResponse;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.enums.DeliveryOrderStatus;
import hu.unideb.inf.core.enums.ReservationStatus;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.exception.DuplicateResourceException;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import hu.unideb.inf.shared.schemas.ValidationConstants;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class DeliveryOrderService {

    private static final String RESOURCE_TYPE = "DeliveryOrder";

    private final DeliveryOrderRepository deliveryOrderRepository;
    private final DeliveryOrderLineRepository deliveryOrderLineRepository;
    private final ProductRepository productRepository;
    private final LotRepository lotRepository;
    private final TaskRepository taskRepository;
    private final StockReservationRepository stockReservationRepository;
    private final StockReservationService stockReservationService;
    private final AuditService auditService;
    private final Clock clock;

    public DeliveryOrderService(
            DeliveryOrderRepository deliveryOrderRepository,
            DeliveryOrderLineRepository deliveryOrderLineRepository,
            ProductRepository productRepository,
            LotRepository lotRepository,
            TaskRepository taskRepository,
            StockReservationRepository stockReservationRepository,
            StockReservationService stockReservationService,
            AuditService auditService,
            Clock clock
    ) {
        this.deliveryOrderRepository = Objects.requireNonNull(
                deliveryOrderRepository,
                "deliveryOrderRepository must not be null"
        );
        this.deliveryOrderLineRepository = Objects.requireNonNull(
                deliveryOrderLineRepository,
                "deliveryOrderLineRepository must not be null"
        );
        this.productRepository = Objects.requireNonNull(productRepository, "productRepository must not be null");
        this.lotRepository = Objects.requireNonNull(lotRepository, "lotRepository must not be null");
        this.taskRepository = Objects.requireNonNull(taskRepository, "taskRepository must not be null");
        this.stockReservationRepository = Objects.requireNonNull(
                stockReservationRepository,
                "stockReservationRepository must not be null"
        );
        this.stockReservationService = Objects.requireNonNull(
                stockReservationService,
                "stockReservationService must not be null"
        );
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public PageResponse<DeliveryOrderResponse> findAll(
            DeliveryOrderStatus status,
            String customerName,
            Pageable pageable
    ) {
        String search = customerName == null ? null : customerName.trim();
        Specification<DeliveryOrderEntity> spec = buildSpecification(status, search);
        if (pageable != null && pageable.isPaged()) {
            Page<DeliveryOrderEntity> page = deliveryOrderRepository.findAll(spec, pageable);
            Map<Long, List<DeliveryOrderLineEntity>> linesByOrderId = loadLinesByOrderId(page.getContent());
            Map<Long, String> usernames = loadOrderUsernames(page.getContent());
            return PageMapper.fromPage(page.map(order -> toResponse(
                    order,
                    linesByOrderId.getOrDefault(order.getId(), List.of()),
                    usernames
            )));
        }

        List<DeliveryOrderEntity> orders = deliveryOrderRepository.findAll(spec);
        Map<Long, List<DeliveryOrderLineEntity>> linesByOrderId = loadLinesByOrderId(orders);
        Map<Long, String> usernames = loadOrderUsernames(orders);
        List<DeliveryOrderResponse> items = orders.stream()
                .map(order -> toResponse(
                        order,
                        linesByOrderId.getOrDefault(order.getId(), List.of()),
                        usernames
                ))
                .toList();
        return PageMapper.paginate(items, pageable);
    }

    public DeliveryOrderResponse findById(Long id) {
        return toResponse(getOrderOrThrow(id));
    }

    @Transactional
    public DeliveryOrderResponse create(DeliveryOrderCreateRequest request, Long createdBy) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(createdBy, "createdBy must not be null");

        String doNumber = request.doNumber().trim();
        if (deliveryOrderRepository.existsByDoNumber(doNumber)) {
            throw DuplicateResourceException.of(RESOURCE_TYPE, "doNumber", doNumber);
        }

        DeliveryOrderEntity order = new DeliveryOrderEntity(
                doNumber,
                request.customerName().trim(),
                DeliveryOrderStatus.OPEN,
                request.dueDate(),
                createdBy
        );
        order.setCreatedAt(Instant.now(clock));

        int lineNo = 1;
        for (DeliveryOrderItemRequest item : request.items()) {
            ProductEntity product = productRepository.findById(item.productId())
                    .filter(ProductEntity::isActive)
                    .orElseThrow(() -> ResourceNotFoundException.of("Product", item.productId()));

            LotEntity requestedLot = null;
            if (item.requestedLotId() != null) {
                requestedLot = lotRepository.findById(item.requestedLotId())
                        .orElseThrow(() -> ResourceNotFoundException.of("Lot", item.requestedLotId()));
                if (!requestedLot.getProduct().getId().equals(product.getId())) {
                    throw new IllegalArgumentException(
                            "A kért sarzs (" + requestedLot.getLotNumber()
                                    + ") nem a megadott termékhez (" + product.getSku() + ") tartozik."
                    );
                }
            }

            order.addLine(new DeliveryOrderLineEntity(
                    order,
                    lineNo++,
                    product,
                    requestedLot,
                    item.requestedQuantity(),
                    0
            ));
        }

        DeliveryOrderEntity saved = deliveryOrderRepository.saveAndFlush(order);
        auditService.recordEvent("DELIVERY_ORDER", saved.getId(), "CREATED", "doNumber=" + saved.getDoNumber(), createdBy);
        return toResponse(saved);
    }

    @Transactional
    public DeliveryOrderResponse cancel(Long id, String reason) {
        return cancel(id, reason, null);
    }

    @Transactional
    public DeliveryOrderResponse cancel(Long id, String reason, Long performedBy) {
        String normalizedReason = normalizeCancelReason(reason);
        DeliveryOrderEntity order = getOrderOrThrow(id);
        if (order.getStatus() == DeliveryOrderStatus.PICKED
                || order.getStatus() == DeliveryOrderStatus.SHIPPED
                || order.getStatus() == DeliveryOrderStatus.CANCELLED) {
            throw new IllegalArgumentException(
                    "A(z) " + order.getStatus() + " státuszú kiszállítási megbízás nem vonható vissza."
            );
        }

        Instant now = Instant.now(clock);
        for (DeliveryOrderLineEntity line : order.getLines()) {
            for (StockReservationEntity reservation : stockReservationRepository.findByDeliveryOrderLineId(line.getId())) {
                if (reservation.getStatus() == ReservationStatus.ACTIVE) {
                    stockReservationService.release(reservation.getId());
                }
            }
        }

        String taskCancelReason = normalizedReason != null ? normalizedReason : "Delivery order cancelled";
        for (TaskEntity task : taskRepository.findByDeliveryOrderId(order.getId())) {
            if (task.getStatus() == TaskStatus.PENDING || task.getStatus() == TaskStatus.IN_PROGRESS) {
                for (TaskLineEntity taskLine : task.getLines()) {
                    for (StockReservationEntity reservation : stockReservationRepository.findByTaskLineId(taskLine.getId())) {
                        if (reservation.getStatus() == ReservationStatus.ACTIVE) {
                            stockReservationService.release(reservation.getId());
                        }
                    }
                }
                task.setStatus(TaskStatus.CANCELLED);
                task.setCancelReason(taskCancelReason);
                task.setCancelledAt(now);
                taskRepository.saveAndFlush(task);
                auditService.recordEvent("TASK", task.getId(), "CANCELLED", taskCancelReason, performedBy);
            }
        }

        order.setStatus(DeliveryOrderStatus.CANCELLED);
        DeliveryOrderEntity saved = deliveryOrderRepository.saveAndFlush(order);
        auditService.recordEvent("DELIVERY_ORDER", saved.getId(), "CANCELLED", normalizedReason, performedBy);
        return toResponse(saved);
    }

    private String normalizeCancelReason(String reason) {
        if (reason == null) {
            return null;
        }
        String trimmed = reason.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > ValidationConstants.REASON_MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "A megszakítás indoklása legfeljebb "
                            + ValidationConstants.REASON_MAX_LENGTH
                            + " karakter lehet."
            );
        }
        return trimmed;
    }

    public DeliveryOrderEntity getOrderOrThrow(Long id) {
        Objects.requireNonNull(id, "id must not be null");
        return deliveryOrderRepository.findByIdWithDetails(id)
                .orElseThrow(() -> ResourceNotFoundException.of(RESOURCE_TYPE, id));
    }

    DeliveryOrderResponse toResponse(DeliveryOrderEntity entity) {
        return toResponse(entity, entity.getLines(), loadOrderUsernames(List.of(entity)));
    }

    private DeliveryOrderResponse toResponse(
            DeliveryOrderEntity entity,
            List<DeliveryOrderLineEntity> lines,
            Map<Long, String> usernames
    ) {
        List<DeliveryOrderItemResponse> items = lines.stream()
                .map(this::toItemResponse)
                .toList();
        return new DeliveryOrderResponse(
                entity.getId(),
                entity.getDoNumber(),
                entity.getCustomerName(),
                entity.getStatus(),
                entity.getDueDate(),
                entity.getCreatedBy(),
                entity.getCreatedBy() != null ? usernames.get(entity.getCreatedBy()) : null,
                items,
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    private Specification<DeliveryOrderEntity> buildSpecification(DeliveryOrderStatus status, String search) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (search != null && !search.isEmpty()) {
                predicates.add(cb.like(
                        cb.lower(root.get("customerName")),
                        "%" + search.toLowerCase(Locale.ROOT) + "%"
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Map<Long, List<DeliveryOrderLineEntity>> loadLinesByOrderId(List<DeliveryOrderEntity> orders) {
        if (orders.isEmpty()) {
            return Map.of();
        }
        List<Long> orderIds = orders.stream().map(DeliveryOrderEntity::getId).toList();
        Map<Long, List<DeliveryOrderLineEntity>> grouped = new HashMap<>();
        for (DeliveryOrderLineEntity line : deliveryOrderLineRepository
                .findByDeliveryOrderIdInOrderByDeliveryOrderIdAscLineNoAsc(orderIds)) {
            grouped.computeIfAbsent(line.getDeliveryOrder().getId(), key -> new ArrayList<>()).add(line);
        }
        return grouped;
    }

    private Map<Long, String> loadOrderUsernames(List<DeliveryOrderEntity> orders) {
        return auditService.loadUsernames(orders.stream().map(DeliveryOrderEntity::getCreatedBy).toList());
    }

    private DeliveryOrderItemResponse toItemResponse(DeliveryOrderLineEntity line) {
        ProductEntity product = line.getProduct();
        Long lotId = line.getRequestedLot() != null ? line.getRequestedLot().getId() : null;
        return new DeliveryOrderItemResponse(
                line.getId(),
                product.getId(),
                product.getSku(),
                product.getName(),
                lotId,
                line.getQuantity(),
                line.getPickedQuantity()
        );
    }
}
