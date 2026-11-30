package dutkercz.hi_backend.dto.stay;

import dutkercz.hi_backend.model.enums.PaymentMethod;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record StayConsumptionRequest(
        @NotNull
        @Positive
        Long productId,
        @NotNull
        @Min(1)
        Integer quantity,
        PaymentMethod paymentMethod
) {
}
