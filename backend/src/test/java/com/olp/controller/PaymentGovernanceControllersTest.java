package com.olp.controller;

import com.olp.dto.PaymentSimulationDtos.*;
import com.olp.dto.RefundRequest;
import com.olp.entity.Course;
import com.olp.entity.CourseStatus;
import com.olp.entity.User;
import com.olp.repository.CourseRepository;
import com.olp.service.CurrencyService;
import com.olp.service.ExceptionalRefundService;
import com.olp.service.FinancialGovernanceService;
import com.olp.service.PaymentPolicyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentGovernanceControllersTest {

    @Mock private CurrencyService currencyService;
    @Mock private ExceptionalRefundService exceptionalRefundService;
    @Mock private FinancialGovernanceService governanceService;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private PaymentPolicyService paymentPolicyService;
    @Mock private CourseRepository courseRepository;

    @Test
    void currencyController_validatesAmountAndDelegatesRatesConversionsAndUpdates() {
        CurrencyController controller = new CurrencyController(currencyService);
        User admin = new User("Adm", "a@olp.test", "h", "admin");

        when(currencyService.getSupportedCurrencies()).thenReturn(Map.of("INR", 1.0));
        assertEquals(Map.of("INR", 1.0), controller.getRates().getBody());

        when(currencyService.convertFromInr(BigDecimal.valueOf(499), "USD"))
                .thenReturn(Map.of("convertedAmount", 6.0));
        assertEquals(Map.of("convertedAmount", 6.0), controller.convertCurrency(null).getBody());

        when(currencyService.convertFromInr(new BigDecimal("1000"), "EUR"))
                .thenReturn(Map.of("convertedAmount", 11.0));
        assertEquals(Map.of("convertedAmount", 11.0),
                controller.convertCurrency(Map.of("amount", " 1000 ", "targetCurrency", " EUR ")).getBody());

        assertThrows(IllegalArgumentException.class,
                () -> controller.convertCurrency(Map.of("amount", "not-a-number")));

        assertThrows(IllegalArgumentException.class, () -> controller.updateRate(admin, null));
        CurrencyRateUpdateRequest req = new CurrencyRateUpdateRequest("USD", new BigDecimal("85.0"));
        when(currencyService.updateRate(admin, "USD", new BigDecimal("85.0"))).thenReturn(Map.of("USD", 85.0));
        assertEquals(Map.of("USD", 85.0), controller.updateRate(admin, req));
    }

    @Test
    void exceptionalRefundController_parsesApprovedAmountValidatesNullsAndDelegates() {
        ExceptionalRefundController controller = new ExceptionalRefundController(exceptionalRefundService);
        User user = new User("Adm", "a@olp.test", "h", "admin");
        RefundRequest req = new RefundRequest();

        when(exceptionalRefundService.request(user, req)).thenReturn(Map.of("status", "requested"));
        assertEquals("requested", controller.request(user, req).get("status"));

        when(exceptionalRefundService.list(user)).thenReturn(List.of(Map.of("id", "e1")));
        assertEquals(1, controller.list(user).size());

        RefundQueueResponse qResp = new RefundQueueResponse(List.of(), 0, 0L, java.time.LocalDateTime.now());
        when(exceptionalRefundService.queue(user, "pending", "", 0, 20)).thenReturn(qResp);
        assertSame(qResp, controller.queue(user, "pending", "", 0, 20));

        assertThrows(IllegalArgumentException.class, () -> controller.decide(user, "e1", null));
        assertThrows(IllegalArgumentException.class,
                () -> controller.decide(user, "e1", Map.of("approvedAmount", "abc")));

        when(exceptionalRefundService.decide(user, "e1", "approve", "ok", new BigDecimal("250.50")))
                .thenReturn(Map.of("status", "approved"));
        assertEquals("approved", controller.decide(user, "e1",
                Map.of("decision", "approve", "reason", "ok", "approvedAmount", " 250.50 ")).get("status"));
    }

    @Test
    void financialGovernanceController_validatesBoundsAndRoutesTwoAndThreeArgPolicyUpdates() {
        FinancialGovernanceController controller = new FinancialGovernanceController(governanceService, jdbcTemplate);
        User admin = new User("Adm", "a@olp.test", "h", "admin");

        when(governanceService.policy()).thenReturn(Map.of("withholdingRate", 0.1));
        assertEquals(Map.of("withholdingRate", 0.1), controller.policy(admin));
        verify(governanceService).admin(admin);

        assertThrows(IllegalArgumentException.class, () -> controller.update(admin, null));

        FinancialGovernancePolicyRequest noTaxReq = new FinancialGovernancePolicyRequest(365, 180, new BigDecimal("0.10"), null);
        when(governanceService.update(admin, 365, 180, new BigDecimal("0.10"))).thenReturn(Map.of("saved", true));
        assertEquals(Map.of("saved", true), controller.update(admin, noTaxReq));

        FinancialGovernancePolicyRequest withTaxReq = new FinancialGovernancePolicyRequest(365, 180, new BigDecimal("0.10"), new BigDecimal("0.18"));
        when(governanceService.update(admin, 365, 180, new BigDecimal("0.10"), new BigDecimal("0.18")))
                .thenReturn(Map.of("savedTax", true));
        assertEquals(Map.of("savedTax", true), controller.update(admin, withTaxReq));

        assertThrows(IllegalArgumentException.class, () -> controller.ledger(admin, -1, 50));
        assertThrows(IllegalArgumentException.class, () -> controller.ledger(admin, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> controller.ledger(admin, 0, 201));
        assertThrows(IllegalArgumentException.class, () -> controller.ledger(admin, 1_000_001, 50));

        when(jdbcTemplate.queryForList(anyString(), eq(10), eq(10L))).thenReturn(List.of(Map.of("id", 5)));
        when(jdbcTemplate.queryForObject("SELECT count(*) FROM financial_ledger", Long.class)).thenReturn(null);
        Map<String, Object> ledger = controller.ledger(admin, 1, 10);
        assertEquals(0L, ledger.get("total"));
        assertEquals(1, ((List<?>) ledger.get("records")).size());
    }

    @Test
    void paymentPolicyController_enforcesCourseExistenceFiltersPublishedCatalogAndUpdatesPolicies() {
        PaymentPolicyController noRepoController = new PaymentPolicyController(paymentPolicyService);
        assertTrue(noRepoController.catalog().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> noRepoController.quote(10));

        PaymentPolicyController controller = new PaymentPolicyController(paymentPolicyService, courseRepository);
        User admin = new User("Adm", "a@olp.test", "h", "admin");

        assertThrows(IllegalArgumentException.class, () -> controller.course(admin, 10, null));
        when(courseRepository.existsById(10)).thenReturn(false);
        assertThrows(IllegalArgumentException.class,
                () -> controller.course(admin, 10, new CoursePaymentPolicyUpdateRequest(BigDecimal.TEN, BigDecimal.ZERO)));

        when(courseRepository.existsById(10)).thenReturn(true);
        when(paymentPolicyService.updateCourse(admin, 10, new BigDecimal("999"), new BigDecimal("0.18")))
                .thenReturn(Map.of("courseId", 10));
        assertEquals(Map.of("courseId", 10),
                controller.course(admin, 10, new CoursePaymentPolicyUpdateRequest(new BigDecimal("999"), new BigDecimal("0.18"))));

        Course pub = new Course(admin, "Published", "d", CourseStatus.PUBLISHED);
        pub.setId(1);
        Course draft = new Course(admin, "Draft", "d", CourseStatus.DRAFT);
        draft.setId(2);
        when(courseRepository.findById(1)).thenReturn(Optional.of(pub));
        when(courseRepository.findById(99)).thenReturn(Optional.empty());
        when(paymentPolicyService.price(pub)).thenReturn(new BigDecimal("499.00"));
        assertEquals(new BigDecimal("499.00"), controller.quote(1).get("amount"));
        assertThrows(IllegalArgumentException.class, () -> controller.quote(99));

        when(courseRepository.findAll()).thenReturn(List.of(pub, draft));
        List<Map<String, Object>> cat = controller.catalog();
        assertEquals(1, cat.size());
        assertEquals(1, cat.get(0).get("courseId"));

        when(paymentPolicyService.current()).thenReturn(Map.of("commissionRate", 0.2));
        assertEquals(Map.of("commissionRate", 0.2), controller.current());

        assertThrows(IllegalArgumentException.class, () -> controller.update(admin, null));
        PaymentPolicyUpdateRequest platReq = new PaymentPolicyUpdateRequest(new BigDecimal("0.25"), new BigDecimal("0.18"), new BigDecimal("799"));
        when(paymentPolicyService.update(admin, new BigDecimal("0.25"), new BigDecimal("0.18"), new BigDecimal("799")))
                .thenReturn(Map.of("ok", true));
        assertEquals(Map.of("ok", true), controller.update(admin, platReq));
    }
}
