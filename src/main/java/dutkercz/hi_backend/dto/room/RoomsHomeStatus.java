package dutkercz.hi_backend.dto.room;

import java.util.List;

public record RoomsHomeStatus(
        Integer totalRooms,
        Long occupiedRooms,
        Long availableRooms,
        Long roomsWithPendingPayment,
        List<RoomForCardDto> rooms
) {
}
