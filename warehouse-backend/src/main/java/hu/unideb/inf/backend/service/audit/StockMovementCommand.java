package hu.unideb.inf.backend.service.audit;

import hu.unideb.inf.backend.model.entity.DeliveryOrderEntity;
import hu.unideb.inf.backend.model.entity.InventoryItemEntity;
import hu.unideb.inf.backend.model.entity.LotEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.model.entity.TaskEntity;
import hu.unideb.inf.core.enums.MovementType;

public record StockMovementCommand(
        MovementType movementType,
        LotEntity lot,
        InventoryItemEntity inventoryItem,
        ShelfEntity fromShelf,
        Integer fromTierLevel,
        ShelfEntity toShelf,
        Integer toTierLevel,
        int quantity,
        String reason,
        TaskEntity task,
        DeliveryOrderEntity deliveryOrder,
        Long performedBy
) {
    public static StockMovementCommand inbound(
            LotEntity lot,
            InventoryItemEntity item,
            ShelfEntity toShelf,
            int toTierLevel,
            int quantity,
            Long performedBy
    ) {
        return inbound(lot, item, toShelf, toTierLevel, quantity, null, performedBy);
    }

    public static StockMovementCommand inbound(
            LotEntity lot,
            InventoryItemEntity item,
            ShelfEntity toShelf,
            int toTierLevel,
            int quantity,
            TaskEntity task,
            Long performedBy
    ) {
        return new StockMovementCommand(
                MovementType.INBOUND,
                lot,
                item,
                null,
                null,
                toShelf,
                toTierLevel,
                quantity,
                null,
                task,
                null,
                performedBy
        );
    }

    public static StockMovementCommand transfer(
            LotEntity lot,
            InventoryItemEntity targetItem,
            ShelfEntity fromShelf,
            int fromTierLevel,
            ShelfEntity toShelf,
            int toTierLevel,
            int quantity,
            String reason,
            TaskEntity task,
            Long performedBy
    ) {
        return new StockMovementCommand(
                MovementType.TRANSFER,
                lot,
                targetItem,
                fromShelf,
                fromTierLevel,
                toShelf,
                toTierLevel,
                quantity,
                reason,
                task,
                null,
                performedBy
        );
    }

    public static StockMovementCommand picking(
            LotEntity lot,
            InventoryItemEntity sourceItem,
            ShelfEntity fromShelf,
            Integer fromTierLevel,
            int quantity,
            String reason,
            TaskEntity task,
            DeliveryOrderEntity deliveryOrder,
            Long performedBy
    ) {
        return new StockMovementCommand(
                MovementType.PICKING,
                lot,
                sourceItem,
                fromShelf,
                fromTierLevel,
                null,
                null,
                quantity,
                reason,
                task,
                deliveryOrder,
                performedBy
        );
    }

    public static StockMovementCommand scrap(
            LotEntity lot,
            InventoryItemEntity item,
            ShelfEntity fromShelf,
            int fromTierLevel,
            int quantity,
            String reason,
            TaskEntity task,
            Long performedBy
    ) {
        return new StockMovementCommand(
                MovementType.SCRAP,
                lot,
                item,
                fromShelf,
                fromTierLevel,
                null,
                null,
                quantity,
                reason,
                task,
                null,
                performedBy
        );
    }
}
