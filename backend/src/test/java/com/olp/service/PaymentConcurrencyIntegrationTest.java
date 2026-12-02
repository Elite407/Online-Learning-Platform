package com.olp.service;

import com.olp.dto.CreatePaymentOrderRequest;
import com.olp.dto.PaymentOrderResponse;
import com.olp.dto.PaymentTransactionResponse;
import com.olp.dto.RefundRequest;
import com.olp.dto.RefundResponse;
import com.olp.entity.*;
import com.olp.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Database-backed tests verifying that repeated or simultaneous requests
 * cannot create duplicate enrollments, duplicate refunds, or duplicate instructor earnings.
 * Uses an in-memory database with true multi-threaded execution.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = PaymentConcurrencyIntegrationTest.TestConfig.class)
class PaymentConcurrencyIntegrationTest {

    @Configuration
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackages = "com.olp.repository")
    static class TestConfig {

        @Bean
        public DataSource dataSource() {
            DriverManagerDataSource ds = new DriverManagerDataSource();
            ds.setDriverClassName("org.h2.Driver");
            ds.setUrl("jdbc:h2:mem:payment-concurrency-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
            ds.setUsername("sa");
            ds.setPassword("");
            return ds;
        }

        @Bean
        public LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
            LocalContainerEntityManagerFactoryBean em = new LocalContainerEntityManagerFactoryBean();
            em.setDataSource(dataSource);
            em.setPackagesToScan("com.olp.entity");
            em.setJpaVendorAdapter(new HibernateJpaVendorAdapter());

            Map<String, Object> properties = new HashMap<>();
            properties.put("hibernate.hbm2ddl.auto", "create-drop");
            properties.put("hibernate.dialect", "org.hibernate.dialect.H2Dialect");
            properties.put("hibernate.show_sql", false);
            em.setJpaPropertyMap(properties);
            return em;
        }

        @Bean
        public PlatformTransactionManager transactionManager(LocalContainerEntityManagerFactoryBean emf) {
            return new JpaTransactionManager(Objects.requireNonNull(emf.getObject()));
        }

        @Bean
        public org.springframework.jdbc.core.JdbcTemplate jdbcTemplate(DataSource dataSource) {
            return new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        }

        @Bean
        public EmailService emailService() {
            return mock(EmailService.class);
        }

        @Bean
        public RazorpayGatewayClient razorpayGatewayClient() {
            return new RazorpayGatewayClient();
        }

        @Bean
        public CouponService couponService() {
            CouponService cs = mock(CouponService.class);
            when(cs.validateAndApply(any(), any(), any())).thenReturn(Map.of("discountAmount", BigDecimal.ZERO, "couponCode", ""));
            return cs;
        }

        @Bean
        public WalletService walletService(WalletRepository walletRepository, WalletTransactionRepository transactionRepository) {
            return new WalletService(walletRepository, transactionRepository);
        }

        @Bean
        public InvoiceService invoiceService(PaymentRepository paymentRepository) {
            return new InvoiceService(paymentRepository);
        }

        @Bean
        public PaymentService paymentService(PaymentRepository paymentRepository,
                                             CourseRepository courseRepository,
                                             EnrollmentRepository enrollmentRepository,
                                             InstructorEarningRepository instructorEarningRepository,
                                             CouponService couponService,
                                             EmailService emailService,
                                             InvoiceService invoiceService,
                                             UserRepository userRepository,
                                             WalletService walletService) {
            return new PaymentService(paymentRepository, courseRepository, enrollmentRepository,
                    instructorEarningRepository, couponService, emailService, invoiceService, userRepository, walletService);
        }

        @Bean
        public RefundService refundService(PaymentRepository paymentRepository,
                                           RefundRepository refundRepository,
                                           EnrollmentRepository enrollmentRepository,
                                           RazorpayGatewayClient razorpayGatewayClient,
                                           EmailService emailService,
                                           WalletService walletService) {
            return new RefundService(paymentRepository, refundRepository, enrollmentRepository, razorpayGatewayClient, emailService, walletService);
        }

        @Bean public PaymentWebhookSignature paymentWebhookSignature() { return new PaymentWebhookSignature("test-only-secret-32-bytes-minimum-123456"); }
        @Bean
        public PaymentAuditService paymentAuditService(WebhookEventRepository events) {
            return new PaymentAuditService(events);
        }

        @Bean public PaymentEventActions paymentEventActions(PaymentRepository p, RefundRepository r, InstructorEarningRepository e, EnrollmentRepository n, WalletService w, EmailService email) {
            return new PaymentEventActions(p,r,e,n,w,email);
        }
        @Bean public PaymentWebhookService paymentWebhookService(PaymentRepository p, WebhookEventRepository e, PaymentService s, PaymentEventActions a, PaymentWebhookSignature h) {
            return new PaymentWebhookService(p,e,s,a,h);
        }
        @Bean public SimulatedPaymentMethods simulatedPaymentMethods(WebhookEventRepository e, PaymentRepository p, WalletRepository w, PaymentService s) {
            return new SimulatedPaymentMethods(e,p,w,s);
        }

        @Bean
        public InstructorPayoutService instructorPayoutService(InstructorEarningRepository instructorEarningRepository) {
            return new InstructorPayoutService(instructorEarningRepository);
        }
    }

    @Autowired private PaymentWebhookSignature signatures;
    @Autowired private PaymentService paymentService;
    @Autowired private RefundService refundService;
    @Autowired private PaymentWebhookService paymentWebhookService;
    @Autowired private WalletService walletService;
    @Autowired private UserRepository userRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private InstructorEarningRepository instructorEarningRepository;
    @Autowired private RefundRepository refundRepository;
    @Autowired private WalletRepository walletRepository;
    @Autowired private WalletTransactionRepository walletTransactionRepository;
    @Autowired private WebhookEventRepository webhookEventRepository;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private User student;
    private User instructor;
    private Course course;

    @BeforeEach
    void setUp() {
        refundRepository.deleteAll();
        instructorEarningRepository.deleteAll();
        enrollmentRepository.deleteAll();
        paymentRepository.deleteAll();
        walletTransactionRepository.deleteAll();
        walletRepository.deleteAll();
        courseRepository.deleteAll();
        userRepository.deleteAll();
        webhookEventRepository.deleteAll();

        student = new User("Test Student", "student@olp.com", "hash", "student", "active");
        student = userRepository.save(student);

        instructor = new User("Dr. Tech Instructor", "instructor@olp.com", "hash", "instructor", "active");
        instructor = userRepository.save(instructor);

        course = new Course(instructor, "Concurrent Systems in Java", "High performance programming", CourseStatus.PUBLISHED);
        course = courseRepository.save(course);
    }

    @AfterEach
    void tearDown() {
        refundRepository.deleteAll();
        instructorEarningRepository.deleteAll();
        enrollmentRepository.deleteAll();
        paymentRepository.deleteAll();
        walletTransactionRepository.deleteAll();
        walletRepository.deleteAll();
        courseRepository.deleteAll();
        userRepository.deleteAll();
        webhookEventRepository.deleteAll();
    }

    @Test
    @DisplayName("Concurrency: Simultaneous payment confirmations cannot create duplicate enrollments or earnings")
    void testConcurrentPaymentConfirmation_NoDuplicateEnrollmentsOrRoyalties() throws Exception {
        // Create a pending payment order
        course.setPrice(new BigDecimal("1000.00"));
        courseRepository.save(course);
        CreatePaymentOrderRequest request = new CreatePaymentOrderRequest(course.getId(), new BigDecimal("1000.00"), "INR");
        PaymentOrderResponse order = paymentService.createPaymentOrder(student, request);
        assertNotNull(order);
        String orderId = order.getOrderId();

        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                readyLatch.countDown();
                try {
                    startLatch.await();
                    PaymentTransactionResponse resp = paymentService.confirmPayment(orderId);
                    if ("success".equalsIgnoreCase(resp.getStatus())) {
                        successCount.incrementAndGet();
                    }
                } catch (Exception ignored) {
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        readyLatch.await();
        startLatch.countDown(); // Release all threads simultaneously
        doneLatch.await(5, TimeUnit.SECONDS);
        executor.shutdown();

        // 1. Payment status must be success
        Payment finalPayment = paymentRepository.findByOrderId(orderId).orElseThrow();
        assertEquals("success", finalPayment.getStatus());

        // 2. Exactly ONE enrollment row in the database
        List<Enrollment> enrollments = enrollmentRepository.findAll();
        assertEquals(1, enrollments.size(), "Duplicate enrollments were created!");
        assertEquals(student.getId(), enrollments.get(0).getStudent().getId());
        assertEquals(course.getId(), enrollments.get(0).getCourse().getId());

        // 3. Exactly ONE instructor earning row in the database
        List<InstructorEarning> earnings = instructorEarningRepository.findAll();
        assertEquals(1, earnings.size(), "Duplicate instructor earnings were created!");
        assertEquals(new BigDecimal("800.00"), earnings.get(0).getNetInstructorEarning());
        assertEquals(new BigDecimal("200.00"), earnings.get(0).getPlatformCommission());
    }

    @Test
    @DisplayName("Concurrency: Simultaneous refund requests cannot create duplicate refunds")
    void testConcurrentRefundRequests_NoDuplicateRefunds() throws Exception {
        // Prepare an order and confirm it
        course.setPrice(new BigDecimal("500.00"));
        courseRepository.save(course);
        CreatePaymentOrderRequest orderReq = new CreatePaymentOrderRequest(course.getId(), new BigDecimal("500.00"), "INR");
        PaymentOrderResponse order = paymentService.createPaymentOrder(student, orderReq);
        PaymentTransactionResponse confirmed = paymentService.confirmPayment(order.getOrderId());
        assertEquals("success", confirmed.getStatus());

        assertTrue(enrollmentRepository.existsByStudentIdAndCourseId(student.getId(), course.getId()));

        int threadCount = 8;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        AtomicInteger processedRefunds = new AtomicInteger(0);
        AtomicInteger rejectedRefunds = new AtomicInteger(0);

        RefundRequest refundReq = new RefundRequest(order.getOrderId(), new BigDecimal("500.00"), "Duplicate course registration");

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                readyLatch.countDown();
                try {
                    startLatch.await();
                    RefundResponse resp = refundService.processRefund(student, refundReq);
                    if ("processed".equalsIgnoreCase(resp.getStatus())) {
                        processedRefunds.incrementAndGet();
                    }
                } catch (IllegalArgumentException e) {
                    // Already refunded caught!
                    rejectedRefunds.incrementAndGet();
                } catch (Exception ignored) {
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        readyLatch.await();
        startLatch.countDown();
        doneLatch.await(5, TimeUnit.SECONDS);
        executor.shutdown();

        // Exactly ONE refund persisted
        List<Refund> refunds = refundRepository.findAll();
        assertEquals(1, refunds.size(), "Duplicate refunds were recorded!");

        // Enrollment must be revoked
        assertFalse(enrollmentRepository.existsByStudentIdAndCourseId(student.getId(), course.getId()),
                "Enrollment should have been revoked upon refund!");

        // Payment status must be refunded
        Payment p = paymentRepository.findByOrderId(order.getOrderId()).orElseThrow();
        assertEquals("refunded", p.getRefundStatus());
    }

    @Test
    @DisplayName("Webhook Safety: Failure event cannot overwrite a completed payment or revoke enrollment")
    void testWebhookFailure_CannotOverwriteCompletedPayment() {
        // Complete an order first
        course.setPrice(new BigDecimal("499.00"));
        courseRepository.save(course);
        CreatePaymentOrderRequest orderReq = new CreatePaymentOrderRequest(course.getId(), new BigDecimal("499.00"), "INR");
        PaymentOrderResponse order = paymentService.createPaymentOrder(student, orderReq);
        paymentService.confirmPayment(order.getOrderId());

        Payment completed = paymentRepository.findByOrderId(order.getOrderId()).orElseThrow();
        assertEquals("success", completed.getStatus());
        assertTrue(enrollmentRepository.existsByStudentIdAndCourseId(student.getId(), course.getId()));

        // Simulate a late or malicious failure webhook arriving for the completed payment
        String failureWebhook = String.format("""
                {
                  "event": "payment.failed",
                  "event_id": "evt_late_fail_12345",
                  "order_id": "%s",
                  "reason": "Late banking reversal notification"
                }
                """, order.getOrderId());

        boolean handled = paymentWebhookService.processWebhook(failureWebhook, signatures.sign(failureWebhook));
        assertTrue(handled);

        // Verification: Status MUST still be "success", enrollment preserved!
        Payment afterWebhook = paymentRepository.findByOrderId(order.getOrderId()).orElseThrow();
        assertEquals("success", afterWebhook.getStatus(), "Failure webhook must NOT overwrite completed payment!");
        assertTrue(enrollmentRepository.existsByStudentIdAndCourseId(student.getId(), course.getId()),
                "Student enrollment must NOT be revoked by a failure webhook on a completed order!");
    }

    @Test
    @DisplayName("Wallet Checkout: Partial wallet balance deduction connected to order checkout")
    void testWalletCheckout_DeductionAndEnrollment() {
        // Student receives ₹200 wallet reward
        walletService.creditWallet(student, new BigDecimal("200.00"), "Sign up achievement bonus");
        assertEquals(new BigDecimal("200.00"), walletService.getBalance(student));

        // Checkout course of ₹500 with useWallet = true
        course.setPrice(new BigDecimal("500.00"));
        courseRepository.save(course);
        CreatePaymentOrderRequest orderReq = new CreatePaymentOrderRequest(course.getId(), new BigDecimal("500.00"), "INR");
        orderReq.setUseWallet(true);

        PaymentOrderResponse order = paymentService.createPaymentOrder(student, orderReq);
        assertNotNull(order);

        // Net payable should be 500 - 200 = 300
        assertEquals(0, new BigDecimal("300.00").compareTo(order.getAmount()));
        assertEquals(new BigDecimal("200.00"), order.getWalletAmountUsed());

        // Wallet balance should now be 0
        assertEquals(0, BigDecimal.ZERO.compareTo(walletService.getBalance(student)));

        // Confirm remaining payment (simulated QR capture of ₹300)
        PaymentTransactionResponse txn = paymentService.confirmPayment(order.getOrderId());
        assertEquals("success", txn.getStatus());

        // Student is enrolled
        assertTrue(enrollmentRepository.existsByStudentIdAndCourseId(student.getId(), course.getId()));
    }

    @Test
    @DisplayName("Order Expiry: Expired order cannot be confirmed and throws IllegalStateException")
    void testAutomaticOrderExpiry_CannotConfirmExpiredOrder() {
        course.setPrice(new BigDecimal("499.00"));
        courseRepository.save(course);
        CreatePaymentOrderRequest orderReq = new CreatePaymentOrderRequest(course.getId(), new BigDecimal("499.00"), "INR");
        PaymentOrderResponse order = paymentService.createPaymentOrder(student, orderReq);

        // Simulate order created 25 minutes ago via direct JDBC update (bypassing JPA updatable=false)
        jdbcTemplate.update("UPDATE payments SET created_at = ? WHERE order_id = ?",
                java.time.LocalDateTime.now().minusMinutes(25), order.getOrderId());

        // Attempting to confirm payment on expired order must throw IllegalStateException
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> {
            paymentService.confirmPayment(order.getOrderId());
        });
        assertTrue(ex.getMessage().contains("expired"));

        Payment after = paymentRepository.findByOrderId(order.getOrderId()).orElseThrow();
        assertEquals("expired", after.getStatus());
        assertFalse(enrollmentRepository.existsByStudentIdAndCourseId(student.getId(), course.getId()));
    }
}
