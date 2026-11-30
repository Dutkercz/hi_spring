package dutkercz.hi_backend.dto.stay;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record StayResponseDto(
        Long id,
        ClientSummaryResponse client,
        RoomSummaryResponse room,
        LocalDateTime checkIn,
        LocalDateTime checkOut,
        Long dailyRates,
        BigDecimal dailyPrice,
        BigDecimal paidPrice,
        BigDecimal remainingPrice,
        BigDecimal totalPrice,
        Boolean isPaid,
        String stayStatus,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        List<StayConsumptionResponseDto> consumptions
) {
    public record ClientSummaryResponse(Long id, String firstName, String lastName) {}
    public record RoomSummaryResponse(Long id, String roomNumber) {}
}
