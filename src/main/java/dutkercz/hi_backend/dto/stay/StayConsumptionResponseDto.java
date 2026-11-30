package dutkercz.hi_backend.dto.stay;

import dutkercz.hi_backend.model.enums.PaymentMethod;

import java.math.BigDecimal;

public record StayConsumptionResponseDto(
        Long id,
        Long productId,
        String productName,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal totalPrice,
        PaymentMethod paymentMethod
) {
}
