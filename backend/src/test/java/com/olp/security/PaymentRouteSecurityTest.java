package com.olp.security;
import com.olp.controller.PaymentController;
import com.olp.entity.*;
import com.olp.repository.*;
import com.olp.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@ExtendWith(SpringExtension.class) @WebAppConfiguration
@ContextConfiguration(classes=PaymentRouteSecurityTest.Config.class)
class PaymentRouteSecurityTest {
 @Configuration @EnableWebMvc @Import({SecurityConfig.class,PaymentAccess.class,PaymentController.class})
 static class Config {
  @Bean TraceIdFilter traceIdFilter(){return new TraceIdFilter();}
  @Bean CustomAccessDeniedHandler customAccessDeniedHandler(){return new CustomAccessDeniedHandler();}
  @Bean CustomAuthenticationEntryPoint customAuthenticationEntryPoint(){return new CustomAuthenticationEntryPoint();}
  @Bean com.olp.service.PaymentAuditService paymentAuditService(){return mock(com.olp.service.PaymentAuditService.class);}
  @Bean PaymentRepository paymentRepository(){return mock(PaymentRepository.class);}
  @Bean PaymentService paymentService(){return mock(PaymentService.class);}
  @Bean JwtAuthenticationFilter jwtAuthenticationFilter(){return new JwtAuthenticationFilter(mock(JwtUtil.class),mock(UserRepository.class),new com.fasterxml.jackson.databind.ObjectMapper());}
 }
 @Autowired WebApplicationContext context; @Autowired PaymentRepository repo; @Autowired PaymentService service;
 MockMvc mvc;User owner;
 @BeforeEach void setup(){reset(repo,service);mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();owner=new User("Owner","o@test.invalid","hash","student","active");owner.setId(1);
  Payment p=new Payment();p.setStudent(owner);when(repo.findByOrderId("OLP-TEST")).thenReturn(Optional.of(p));
 }
 UsernamePasswordAuthenticationToken auth(User u){return new UsernamePasswordAuthenticationToken(u,null,List.of(new SimpleGrantedAuthority("ROLE_"+u.getRole())));}
 @Test void anonymousCannotReadHistoryOrConfirm() throws Exception {
  mvc.perform(get("/api/payments/my-transactions")).andExpect(status().isUnauthorized());
  mvc.perform(post("/api/payments/confirm/OLP-TEST")).andExpect(status().isUnauthorized());verifyNoInteractions(service);
 }
 @Test void onlyOwnerCanConfirm() throws Exception {
  User other=new User("Other","x@test.invalid","hash","student","active");other.setId(2);
  mvc.perform(post("/api/payments/confirm/OLP-TEST").with(authentication(auth(other)))).andExpect(status().isForbidden());
  mvc.perform(post("/api/payments/confirm/OLP-TEST").with(authentication(auth(owner)))).andExpect(status().isOk());verify(service,times(1)).confirmPayment("OLP-TEST");
 }
 @Test void studentCannotIssueRewardsOrGatewayEvents() throws Exception {
  mvc.perform(post("/api/payments/wallet/add-reward").with(authentication(auth(owner)))).andExpect(status().isForbidden());
  mvc.perform(post("/api/payments/simulator/events").with(authentication(auth(owner)))).andExpect(status().isForbidden());
 }
}
