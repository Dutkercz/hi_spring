package dutkercz.hi_backend.model;

import dutkercz.hi_backend.model.enums.StayStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@ToString
@Table(name = "tb_stays")
public class Stay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    private Client client;

    @ManyToOne
    private Room room;

    private BigDecimal dailyPrice;
    private BigDecimal paidPrice;
    private BigDecimal totalPrice;
    private Boolean isPaid;

    private Integer totalGuests;
    private Long dailyRates;

    @Enumerated(EnumType.STRING)
    private StayStatus stayStatus = StayStatus.CURRENT;

    @Column(nullable = false, updatable = false)
    private LocalDateTime checkIn;

    private LocalDateTime checkOut;

    @OneToMany(mappedBy = "stay", cascade = CascadeType.ALL, orphanRemoval = true)
    List<Payment> payments = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL, mappedBy = "stay")
    private List<StayGuest> stayGuests = new ArrayList<>();

    @OneToMany(mappedBy = "stay", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<StayConsumption> consumptions = new ArrayList<>();

    public void addStayGuest(StayGuest stayGuest) {
        stayGuests.add(stayGuest);
        stayGuest.setStay(this);
    }

    public void removeStayGuest(StayGuest stayGuest) {
        stayGuests.remove(stayGuest);
        stayGuest.setStay(null);
    }

    public void addPayment(Payment payment) {
        payments.add(payment);
        payment.setStay(this);
    }

    public void addConsumption(StayConsumption stayConsumption) {
        consumptions.add(stayConsumption);
        stayConsumption.setStay(this);
    }

    public BigDecimal getTotalConsumption() {
        return consumptions.stream().map(StayConsumption::getTotalPrice)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getRemainingPrice() {
        return totalPrice.subtract(paidPrice);
    }

    public void refreshPaidStatus() {
        isPaid = getRemainingPrice().signum() == 0;
    }
}
