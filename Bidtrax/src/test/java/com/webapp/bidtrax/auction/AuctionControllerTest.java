package com.webapp.bidtrax.auction;

import com.webapp.bidtrax.auction.dto.AuctionResponse;
import com.webapp.bidtrax.auction.dto.CreateAuctionRequest;
import com.webapp.bidtrax.common.config.TimeConfig;
import com.webapp.bidtrax.security.CustomUserDetailsService;
import com.webapp.bidtrax.security.JwtService;
import com.webapp.bidtrax.security.SecurityConfig;
import com.webapp.bidtrax.security.UserPrincipal;
import com.webapp.bidtrax.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuctionController.class)
@Import({TimeConfig.class, SecurityConfig.class})
class AuctionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private AuctionService auctionService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    private UserPrincipal mockPrincipal(Long id, String email) {
        User u = new User(email, "Nikola", "encoded-pw");
        ReflectionTestUtils.setField(u, "id", id);
        return new UserPrincipal(u);
    }

    @Test
    void createAuction_authenticatedValidRequest_returns201() throws Exception {
        Instant endsAt = Instant.now().plus(2, ChronoUnit.HOURS);
        CreateAuctionRequest request = new CreateAuctionRequest(
                "Mechanical Keyboard",
                "Custom 75% aluminum build",
                new BigDecimal("150.00"),
                endsAt
        );

        AuctionResponse response = new AuctionResponse(
                10L,
                "Mechanical Keyboard",
                "Custom 75% aluminum build",
                new BigDecimal("150.00"),
                new BigDecimal("150.00"),
                AuctionStatus.ACTIVE,
                endsAt,
                1L,
                "Nikola",
                null,
                Instant.now()
        );

        when(auctionService.createAuction(any(CreateAuctionRequest.class), eq(1L))).thenReturn(response);

        mockMvc.perform(post("/api/v1/auctions")
                        .with(user(mockPrincipal(1L, "nikola@bidtrax.com")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.title").value("Mechanical Keyboard"))
                .andExpect(jsonPath("$.currentPrice").value(150.00))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void createAuction_unauthenticated_returns403() throws Exception {
        CreateAuctionRequest request = new CreateAuctionRequest(
                "Mechanical Keyboard",
                "Desc",
                new BigDecimal("150.00"),
                Instant.now().plus(2, ChronoUnit.HOURS)
        );

        mockMvc.perform(post("/api/v1/auctions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    void createAuction_invalidInput_returns400WithFieldErrors() throws Exception {
        CreateAuctionRequest invalidRequest = new CreateAuctionRequest(
                "",
                "Missing title and past date",
                new BigDecimal("-5.00"),
                Instant.now().minus(1, ChronoUnit.HOURS)
        );

        mockMvc.perform(post("/api/v1/auctions")
                        .with(user(mockPrincipal(1L, "nikola@bidtrax.com")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.validationErrors.title").exists())
                .andExpect(jsonPath("$.validationErrors.startingPrice").exists())
                .andExpect(jsonPath("$.validationErrors.endsAt").exists());
    }

    @Test
    void getAuctionById_notFound_returns404() throws Exception {
        when(auctionService.getAuctionById(999L))
                .thenThrow(new IllegalArgumentException("Auction not found with id: 999"));

        mockMvc.perform(get("/api/v1/auctions/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Auction not found with id: 999"));
    }

    @Test
    void getActiveAuctions_publicEndpoint_returnsPaginatedList() throws Exception {
        AuctionResponse item = new AuctionResponse(
                10L,
                "Mechanical Keyboard",
                "Desc",
                new BigDecimal("150.00"),
                new BigDecimal("175.00"),
                AuctionStatus.ACTIVE,
                Instant.now().plus(1, ChronoUnit.HOURS),
                1L,
                "Nikola",
                null,
                Instant.now()
        );

        when(auctionService.getActiveAuctions(any()))
                .thenReturn(new PageImpl<>(List.of(item), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/api/v1/auctions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(10))
                .andExpect(jsonPath("$.content[0].currentPrice").value(175.00));
    }
}