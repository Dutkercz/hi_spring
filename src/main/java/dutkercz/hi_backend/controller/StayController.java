package dutkercz.hi_backend.controller;

import dutkercz.hi_backend.dto.room.MonthlyOccupationDto;
import dutkercz.hi_backend.dto.stay.*;
import dutkercz.hi_backend.service.StayService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/v1/stays")
@RequiredArgsConstructor
public class StayController {

    private final StayService stayService;

    @PostMapping
    public ResponseEntity<StayResponseDto> newStay(@RequestBody @Valid StayRequestDto requestDto,
                                                   UriComponentsBuilder builder) {
        StayResponseDto responseDto = stayService.newStay(requestDto);
        URI uri = builder.path("/api/v1/stays/{id}").buildAndExpand(responseDto.id()).toUri();
        return ResponseEntity.created(uri).body(responseDto);
    }

    @GetMapping("/{id}")
    public ResponseEntity<StayResponseDto> getStay(@PathVariable Long id) {
        return ResponseEntity.ok(stayService.getStay(id));
    }

    @PutMapping("/add-daily/{id}")
    public ResponseEntity<StayResponseDto> addDaily(@PathVariable Long id){
        return ResponseEntity.ok(stayService.addStay(id));
    }

    @PatchMapping("/{id}/add-payment-amount")
    public ResponseEntity<StayResponseDto> addPaymentAmount(@PathVariable Long id,
                                                            @RequestBody @Valid StayPayment amount) {
        return ResponseEntity.ok(stayService.addPayment(id, amount));
    }

    @PatchMapping("/checkout/{id}")
    public ResponseEntity<Void> stayCheckout(@PathVariable Long id){
        stayService.checkout(id);
        return  ResponseEntity.ok().build();
    }

    @PatchMapping("/update-daily-rates/{id}")
    public ResponseEntity<StayResponseDto> updateStay(@PathVariable Long id){
        return ResponseEntity.ok(stayService.updateDailyRates(id));
    }

    @GetMapping("/monthly-occupation")
    public ResponseEntity<List<MonthlyOccupationDto>> monthlyOccupationBoard(@RequestParam Integer year,
                                                                             @RequestParam Integer month){
        return ResponseEntity.ok(stayService.roomMonthlyStatus(year, month));
    }

    @PatchMapping("/refund/{id}")
    public ResponseEntity<StayResponseDto> refundStayAmount(@PathVariable Long id, @RequestBody RefundDto refundDto){
        return ResponseEntity.ok(stayService.refundStayAmount(id, refundDto));
    }

    @PostMapping("/{id}/add-consumption")
    public ResponseEntity<StayResponseDto> addConsumption(@PathVariable Long id,
            @RequestBody @NotEmpty List<@NotNull @Valid StayConsumptionRequest> request) {
        return ResponseEntity.ok(stayService.addConsumption(id, request));
    }
}
