package dutkercz.hi_backend.controller;

import dutkercz.hi_backend.factory.ClientFactory;
import dutkercz.hi_backend.factory.StayFactory;
import dutkercz.hi_backend.model.Payment;
import dutkercz.hi_backend.model.Product;
import dutkercz.hi_backend.model.Stay;
import dutkercz.hi_backend.model.enums.PaymentMethod;
import dutkercz.hi_backend.model.enums.RoomStatusEnum;
import dutkercz.hi_backend.repository.ClientRepository;
import dutkercz.hi_backend.repository.ProductRepository;
import dutkercz.hi_backend.repository.RoomRepository;
import dutkercz.hi_backend.repository.StayRepository;
import dutkercz.hi_backend.service.utils.HelperStayCalcs;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@WithMockUser
@Transactional
class StayConsumptionControllerTest extends DefaultAbstractContainerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private StayRepository stayRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void immediatePaymentKeepsTheExistingBalanceAndIsPersistedWithTheConsumption() throws Exception {
        var stay = createStay("50.00");
        stay.getRoom().setStatus(RoomStatusEnum.OCCUPIED);
        var water = createWater();

        addConsumption(stay.getId(), """
                [{"productId":%d,"quantity":2,"paymentMethod":"PIX"}]
                """.formatted(water.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPrice").value(168.0))
                .andExpect(jsonPath("$.paidPrice").value(58.0))
                .andExpect(jsonPath("$.remainingPrice").value(110.0))
                .andExpect(jsonPath("$.isPaid").value(false))
                .andExpect(jsonPath("$.consumptions[0].id").isNumber())
                .andExpect(jsonPath("$.consumptions[0].productId").value(water.getId()))
                .andExpect(jsonPath("$.consumptions[0].productName").value("Água sem gás"))
                .andExpect(jsonPath("$.consumptions[0].quantity").value(2))
                .andExpect(jsonPath("$.consumptions[0].unitPrice").value(4.0))
                .andExpect(jsonPath("$.consumptions[0].totalPrice").value(8.0))
                .andExpect(jsonPath("$.consumptions[0].paymentMethod").value("PIX"));

        entityManager.clear();
        var reloaded = stayRepository.findById(stay.getId()).orElseThrow();
        assertThat(reloaded.getPayments()).hasSize(2);
        var payment = reloaded.getConsumptions().getFirst().getPayment();
        assertThat(payment.getAmount()).isEqualByComparingTo("8.00");
        assertThat(payment.getCreationDate()).isEqualTo(LocalDate.now());
        assertThat(productRepository.findById(water.getId()).orElseThrow().getStockQuantity()).isEqualTo(3);

        mockMvc.perform(get("/api/v1/clients/details/{id}", stay.getClient().getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stays[0].remainingPrice").value(110.0))
                .andExpect(jsonPath("$.stays[0].consumptions[0].paymentMethod").value("PIX"));
        mockMvc.perform(get("/api/v1/stays/{id}", stay.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consumptions[0].paymentMethod").value("PIX"));
        mockMvc.perform(get("/api/v1/stays/{id}", stay.getId()).with(anonymous()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/rooms").with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rooms[0].stay.remainingPrice").value(110.0))
                .andExpect(jsonPath("$.rooms[0].stay.consumptions").doesNotExist());
    }

    @Test
    void pendingConsumptionReopensTheBalanceAndMustBeSettledBeforeCheckout() throws Exception {
        var stay = createStay("160.00");
        var water = createWater();

        addConsumption(stay.getId(), """
                [{"productId":%1$d,"quantity":2,"paymentMethod":"CASH"},
                 {"productId":%1$d,"quantity":1}]
                """.formatted(water.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPrice").value(172.0))
                .andExpect(jsonPath("$.paidPrice").value(168.0))
                .andExpect(jsonPath("$.remainingPrice").value(4.0))
                .andExpect(jsonPath("$.isPaid").value(false))
                .andExpect(jsonPath("$.consumptions[1].paymentMethod").doesNotExist());

        mockMvc.perform(patch("/api/v1/stays/checkout/{id}", stay.getId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("A hospedagem não está totalmente paga"));
        addPayment(stay.getId(), "5.00").andExpect(status().isBadRequest());

        // The failed requests mark the enclosing test transaction for rollback, but do not change its data.
        addPayment(stay.getId(), "4.00")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidPrice").value(172.0))
                .andExpect(jsonPath("$.remainingPrice").value(0.0))
                .andExpect(jsonPath("$.isPaid").value(true));
        mockMvc.perform(patch("/api/v1/stays/checkout/{id}", stay.getId()))
                .andExpect(status().isOk());

        addConsumption(stay.getId(), """
                [{"productId":%d,"quantity":1}]
                """.formatted(water.getId()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changingCatalogPriceAndRecalculatingNightsPreservesTheOriginalCharge() throws Exception {
        var stay = createStay("160.00");
        var water = createWater();
        addConsumption(stay.getId(), """
                [{"productId":%d,"quantity":2,"paymentMethod":"PIX"}]
                """.formatted(water.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isPaid").value(true));

        putProduct("STILL_WATER", "6.50", 8).andExpect(status().isOk());
        entityManager.clear();
        mockMvc.perform(put("/api/v1/stays/add-daily/{id}", stay.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPrice").value(328.0))
                .andExpect(jsonPath("$.remainingPrice").value(160.0))
                .andExpect(jsonPath("$.isPaid").value(false));
        mockMvc.perform(patch("/api/v1/stays/update-daily-rates/{id}", stay.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPrice").value(168.0))
                .andExpect(jsonPath("$.remainingPrice").value(0.0))
                .andExpect(jsonPath("$.isPaid").value(true))
                .andExpect(jsonPath("$.consumptions[0].unitPrice").value(4.0));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failedBatchRollsBackStockConsumptionAndPayment() throws Exception {
        var fixture = transactionTemplate.execute(transaction -> {
            var stay = createStay("0.00");
            return new Fixture(stay.getId(), stay.getClient().getId(), createWater().getId());
        });
        try {
            addConsumption(fixture.stayId(), """
                    [{"productId":%1$d,"quantity":2,"paymentMethod":"PIX"},
                     {"productId":%1$d,"quantity":4}]
                    """.formatted(fixture.productId()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Estoque insuficiente para o produto Água sem gás"));

            var stay = stayRepository.findById(fixture.stayId()).orElseThrow();
            assertThat(stay.getTotalPrice()).isEqualByComparingTo("160.00");
            assertThat(stay.getPaidPrice()).isEqualByComparingTo("0.00");
            assertThat(productRepository.findById(fixture.productId()).orElseThrow().getStockQuantity()).isEqualTo(5);
            assertThat(jdbc.queryForObject("select count(*) from tb_consumptions where stay_id = ?",
                    Integer.class, fixture.stayId())).isZero();
            assertThat(jdbc.queryForObject("select count(*) from tb_payments where stay_id = ?",
                    Integer.class, fixture.stayId())).isZero();
        } finally {
            jdbc.update("delete from tb_consumptions where stay_id = ?", fixture.stayId());
            jdbc.update("delete from tb_payments where stay_id = ?", fixture.stayId());
            jdbc.update("delete from tb_stays where id = ?", fixture.stayId());
            clientRepository.deleteById(fixture.clientId());
            productRepository.deleteById(fixture.productId());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"[]", "[null]", "[{\"quantity\":1}]", "[{\"productId\":1}]",
            "[{\"productId\":0,\"quantity\":1}]", "[{\"productId\":1,\"quantity\":0}]"})
    void rejectsInvalidConsumptionRequests(String body) throws Exception {
        addConsumption(Long.MAX_VALUE, body).andExpect(status().isBadRequest());
    }

    @Test
    void returnsNotFoundForUnknownStayOrProduct() throws Exception {
        var stay = createStay("0.00");
        var request = "[{\"productId\":" + Long.MAX_VALUE + ",\"quantity\":1}]";
        addConsumption(Long.MAX_VALUE, request)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Hospedagem não encontrada"));
        addConsumption(stay.getId(), request)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Produto não encontrado"));
    }

    @Test
    void adminCanSetCatalogPriceAndStockAndStaffCanListProducts() throws Exception {
        mockMvc.perform(put("/api/v1/products/SODA")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"price":7.50,"stockQuantity":10}
                                """))
                .andExpect(status().isForbidden());
        putProduct("SODA", "7.50", 10)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNumber());
        putProduct("SODA", "8.00", 0).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productName").value("Coca-Cola lata"))
                .andExpect(jsonPath("$[0].price").value(8.0))
                .andExpect(jsonPath("$[0].stockQuantity").value(0));
    }

    @Test
    void adminCanRegisterACustomProductAndStaffCanLaunchItAsConsumption() throws Exception {
        var request = """
                {"productName":"  Suco de maçã  ","price":6.25,"stockQuantity":12}
                """;
        mockMvc.perform(post("/api/v1/products").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/products").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.productName").value("Suco de maçã"));
        mockMvc.perform(get("/api/v1/products").with(anonymous())).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].productName").value("Suco de maçã"))
                .andExpect(jsonPath("$[0].price").value(6.25))
                .andExpect(jsonPath("$[0].stockQuantity").value(12));

        var product = productRepository.findAll().getFirst();
        var stay = createStay("160.00");
        addConsumption(stay.getId(), """
                [{"productId":%d,"quantity":2}]
                """.formatted(product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consumptions[0].productName").value("Suco de maçã"))
                .andExpect(jsonPath("$.remainingPrice").value(12.5));
        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].stockQuantity").value(10));
        putProduct("SUCO DE MAÇÃ", "7.50", 20)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(product.getId()))
                .andExpect(jsonPath("$.productName").value("Suco de maçã"))
                .andExpect(jsonPath("$.stockQuantity").value(20));
    }

    @Test
    void rejectsBlankNamesAndNamesAlreadyRegisteredWithOtherCapitalization() throws Exception {
        mockMvc.perform(post("/api/v1/products").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"productName":"  ","price":6.25,"stockQuantity":12}
                                """))
                .andExpect(status().isBadRequest());
        productRepository.saveAndFlush(new Product(null, "Suco de uva", new BigDecimal("4.00"), 5));
        mockMvc.perform(post("/api/v1/products").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"productName":"SUCO DE UVA","price":6.25,"stockQuantity":12}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Já existe um produto com esse nome"));
    }

    private Stay createStay(String paidAmount) {
        var room = roomRepository.findById(1L).orElseThrow();
        var client = clientRepository.save(ClientFactory.createClientWithoutId());
        var price = new BigDecimal("160.00");
        var paid = new BigDecimal(paidAmount);
        var stay = StayFactory.createStay(room, price, 1L, client, paid, price, paid.compareTo(price) == 0);
        var checkout = HelperStayCalcs.adjustCheckout(LocalDateTime.now());
        stay.setCheckIn(checkout.toLocalDate().minusDays(1).atTime(14, 0));
        stay.setCheckOut(checkout);
        if (paid.signum() > 0) {
            stay.addPayment(new Payment(null, stay, PaymentMethod.CASH, paid, LocalDate.now()));
        }
        return stayRepository.save(stay);
    }

    private Product createWater() {
        return productRepository.save(new Product(null, "Água sem gás", new BigDecimal("4.00"), 5));
    }

    private ResultActions addConsumption(Long stayId, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/stays/{id}/add-consumption", stayId)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions addPayment(Long stayId, String amount) throws Exception {
        return mockMvc.perform(patch("/api/v1/stays/{id}/add-payment-amount", stayId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"method\":\"CASH\",\"amount\":" + amount + "}"));
    }

    private ResultActions putProduct(String name, String price, int stock) throws Exception {
        return mockMvc.perform(put("/api/v1/products/{name}", name)
                .with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"price\":" + price + ",\"stockQuantity\":" + stock + "}"));
    }

    private record Fixture(Long stayId, Long clientId, Long productId) {}
}
