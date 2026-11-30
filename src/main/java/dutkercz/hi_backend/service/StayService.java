package dutkercz.hi_backend.service;

import dutkercz.hi_backend.dto.room.MonthlyOccupationDto;
import dutkercz.hi_backend.dto.stay.*;
import dutkercz.hi_backend.exceptions.BusinessException;
import dutkercz.hi_backend.exceptions.PaymentException;
import dutkercz.hi_backend.exceptions.ResourceNotFoundException;
import dutkercz.hi_backend.mapper.StayMapper;
import dutkercz.hi_backend.model.*;
import dutkercz.hi_backend.model.enums.PaymentMethod;
import dutkercz.hi_backend.model.enums.RoomStatusEnum;
import dutkercz.hi_backend.model.enums.StayStatus;
import dutkercz.hi_backend.repository.*;
import dutkercz.hi_backend.service.utils.HelperStayCalcs;
import dutkercz.hi_backend.service.validations.room.RoomValidations;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class StayService {

    private final StayMapper stayMapper;
    private final StayRepository stayRepository;
    private final DailyPriceRepository dailyPriceRepository;
    private final RoomRepository roomRepository;
    private final List<RoomValidations> roomValidations;
    private final ClientRepository clientRepository;
    private final ProductRepository productRepository;

    @Transactional
    public StayResponseDto newStay(StayRequestDto request) {
        Client client = clientRepository.findById(request.clientId()).orElseThrow(() ->
                                      new ResourceNotFoundException("Cliente não encontrado"));
        Room room = roomRepository.findById(request.roomId())
                                  .orElseThrow(() -> new ResourceNotFoundException("Apartamento não encontrado"));
        roomValidations.forEach(v -> v.validateRoom(request, room));

        LocalDateTime checkInAjustado = HelperStayCalcs.adjustCheckin(request.checkIn());
        LocalDateTime checkOutAjustado = HelperStayCalcs.adjustCheckout(request.checkOut());

        BigDecimal stayDailyPrice = HelperStayCalcs.calcPerDayPrice(dailyPriceRepository.findAll(),
                                                                    request.totalGuests());

        long dailyRates = HelperStayCalcs.calcDailyRates(checkInAjustado, checkOutAjustado);

        BigDecimal totalPrice = stayDailyPrice.multiply(BigDecimal.valueOf(dailyRates));

        Stay stay = stayMapper.toEntity(request, client, room, checkInAjustado, checkOutAjustado, stayDailyPrice,
                                            totalPrice, dailyRates, StayStatus.CURRENT);
        if(stay.getIsPaid()){
            stay.setPaidPrice(totalPrice);
        }
        room.setStatus(RoomStatusEnum.OCCUPIED);

        stayRepository.save(stay);
        var payment = new Payment(null, stay, request.method(),
                       stay.getPaidPrice(), LocalDate.now());
        stay.addPayment(payment);
        for (StayGuest sg : request.stayGuests()){
            stay.addStayGuest(sg);
        }
        return stayMapper.toResponse(stay);
    }

    @Transactional(readOnly = true)
    public StayResponseDto getStay(Long id) {
        return stayRepository.findById(id).map(stayMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Hospedagem não encontrada"));
    }

    @Transactional
    public StayResponseDto addStay(Long id) {
        var stay = getStayForUpdate(id);
        stay.setCheckOut(stay.getCheckOut().plusDays(1));
        recalculateDailyRates(stay);
        return stayMapper.toResponse(stay);
    }

    @Transactional
    public StayResponseDto addPayment(Long id, StayPayment paymentRequest) {
        var stay = getStayForUpdate(id);
        if (paymentRequest.amount().compareTo(stay.getRemainingPrice()) > 0) {
            throw new PaymentException("O valor do pagamento não pode ser maior que o saldo em aberto da hospedagem");
        }
        if (paymentRequest.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new PaymentException("O valor do pagamento deve ser maior que zero");
        }

        addPaymentAmount(stay, paymentRequest.method(), paymentRequest.amount());
        stay.refreshPaidStatus();
        return stayMapper.toResponse(stay);
    }

    @Transactional
    public void checkout(Long id) {
        Stay stay = getStayForUpdate(id);
        Room room = stay.getRoom();

        long actualDailyRates = HelperStayCalcs.calcDailyRates(stay.getCheckIn(),
                                           HelperStayCalcs.adjustCheckout(LocalDateTime.now()));
        if (stay.getDailyRates() != actualDailyRates){
            throw new BusinessException("O total de diárias não corresponde ao período da hospedagem");
        }

        if (!stay.getIsPaid() || stay.getRemainingPrice().signum() != 0) {
            throw new PaymentException("A hospedagem não está totalmente paga");
        }

        stay.setCheckOut(HelperStayCalcs.adjustCheckout(stay.getCheckOut()));
        stay.setStayStatus(StayStatus.FINISHED);
        room.setStatus(RoomStatusEnum.AVAILABLE);
    }

    @Transactional
    public StayResponseDto updateDailyRates(Long id) {
        var stay = getStayForUpdate(id);
        stay.setCheckOut(HelperStayCalcs.adjustCheckout(LocalDateTime.now()));
        recalculateDailyRates(stay);
        return stayMapper.toResponse(stay);
    }

    public List<MonthlyOccupationDto> roomMonthlyStatus(Integer year, Integer month) {
        var initDate = LocalDate.of(year, month, 1);

        var firstDay = initDate.atTime(12, 1, 0);
        var lastDay = initDate.with(TemporalAdjusters.lastDayOfMonth()).atTime(11 , 59, 0);

        var stays =  stayRepository.findAllByCheckInBetween(firstDay, lastDay);

        return getMonthlyOccupationDtos(stays);
    }


    @Transactional
    public StayResponseDto refundStayAmount(Long id, RefundDto refundDto) {
        var stay = getStayForUpdate(id);
        var paidAmount = stay.getPaidPrice();

        if(refundDto.amount().compareTo(paidAmount) > 0){
            throw new PaymentException("O valor do estorno não pode ser maior que o valor pago");
        }
        stay.setPaidPrice(paidAmount.subtract(refundDto.amount()));
        stay.refreshPaidStatus();
        return stayMapper.toResponse(stay);
    }

    @Transactional
    public StayResponseDto addConsumption(Long id, List<StayConsumptionRequest> request) {
        var stay = getStayForUpdate(id);
        if (stay.getStayStatus() != StayStatus.CURRENT) {
            throw new BusinessException("Só é possível lançar consumos em uma hospedagem ativa");
        }

        var productIds = request.stream().map(StayConsumptionRequest::productId).distinct().toList();
        var products = productRepository.findAllByIdForUpdate(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        if (products.size() != productIds.size()) {
            throw new ResourceNotFoundException("Produto não encontrado");
        }

        for (var item : request) {
            var product = products.get(item.productId());
            if (product.getStockQuantity() < item.quantity()) {
                throw new BusinessException("Estoque insuficiente para o produto " + product.getProductName());
            }
            product.setStockQuantity(product.getStockQuantity() - item.quantity());

            var consumption = new StayConsumption(product, item.quantity());
            stay.addConsumption(consumption);
            var amount = consumption.getTotalPrice();
            stay.setTotalPrice(stay.getTotalPrice().add(amount));
            if (item.paymentMethod() != null) {
                consumption.setPayment(addPaymentAmount(stay, item.paymentMethod(), amount));
            }
        }

        stay.refreshPaidStatus();
        stayRepository.flush();
        return stayMapper.toResponse(stay);
    }

    private static List<MonthlyOccupationDto> getMonthlyOccupationDtos(List<Stay> stays) {
        List<MonthlyOccupationDto> roomStatusList = new ArrayList<>();

        for (Stay stay : stays) {
            var checkin = stay.getCheckIn();
            var checkout = stay.getCheckOut();
            var roomNumber = stay.getRoom().getRoomNumber();
            var clientName = stay.getClient().getFirstName() + " " + stay.getClient().getLastName();
            MonthlyOccupationDto roomStatus = new MonthlyOccupationDto(roomNumber, checkin, checkout, clientName);
            roomStatusList.add(roomStatus);
        }
        return roomStatusList;
    }

    private Payment addPaymentAmount(Stay stay, PaymentMethod method, BigDecimal amount) {
        var payment = new Payment(null, stay, method, amount, LocalDate.now());
        stay.addPayment(payment);
        stay.setPaidPrice(stay.getPaidPrice().add(amount));
        return payment;
    }

    private Stay getStayForUpdate(Long id) {
        return stayRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Hospedagem não encontrada"));
    }

    private void recalculateDailyRates(Stay stay) {
        long dailyRates = HelperStayCalcs.calcDailyRates(stay.getCheckIn(), stay.getCheckOut());
        stay.setDailyRates(dailyRates);
        stay.setTotalPrice(stay.getDailyPrice().multiply(BigDecimal.valueOf(dailyRates))
                .add(stay.getTotalConsumption()));
        stay.refreshPaidStatus();
    }
}
