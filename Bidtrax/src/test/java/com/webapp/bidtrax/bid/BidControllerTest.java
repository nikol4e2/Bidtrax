package com.webapp.bidtrax.bid;

import com.webapp.bidtrax.auction.Auction;
import com.webapp.bidtrax.bid.dto.BidResponse;
import com.webapp.bidtrax.bid.dto.PlaceBidRequest;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BidController.class)
@Import({TimeConfig.class, SecurityConfig.class})
class BidControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private BidService bidService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    private UserPrincipal mockPrincipal(Long id, String email) {
        User u = new User(email, "Marko", "encoded-pw");
        ReflectionTestUtils.setField(u, "id", id);
        return new UserPrincipal(u);
    }

    @Test
    void placeBid_authenticatedValidRequest_returns201() throws Exception {
        User seller = new User("seller@bidtrax.com", "Seller", "pw");
        ReflectionTestUtils.setField(seller, "id", 1L);

        User bidder = new User("bidder@bidtrax.com", "Marko", "pw");
        ReflectionTestUtils.setField(bidder, "id", 2L);

        Auction auction = new Auction(
                "Camera",
                "Sony A7IV",
                new BigDecimal("1200.00"),
                Instant.now().plus(1, ChronoUnit.HOURS),
                seller
        );
        ReflectionTestUtils.setField(auction, "id", 10L);

        Bid savedBid = new Bid(new BigDecimal("1250.00"), auction, bidder);
        ReflectionTestUtils.setField(savedBid, "id", 55L);
        ReflectionTestUtils.setField(savedBid, "createdAt", Instant.now());

        when(bidService.placeBid(eq(10L), eq(2L), eq(new BigDecimal("1250.00"))))
                .thenReturn(savedBid);

        PlaceBidRequest request = new PlaceBidRequest(new BigDecimal("1250.00"));

        mockMvc.perform(post("/api/v1/auctions/10/bids")
                        .with(user(mockPrincipal(2L, "bidder@bidtrax.com")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(55))
                .andExpect(jsonPath("$.amount").value(1250.00))
                .andExpect(jsonPath("$.bidderDisplayName").value("Marko"));
    }

    @Test
    void placeBid_unauthenticated_returns403() throws Exception {
        PlaceBidRequest request = new PlaceBidRequest(new BigDecimal("1250.00"));

        mockMvc.perform(post("/api/v1/auctions/10/bids")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    void placeBid_lowerThanCurrentPrice_returns400() throws Exception {
        when(bidService.placeBid(eq(10L), eq(2L), eq(new BigDecimal("900.00"))))
                .thenThrow(new IllegalArgumentException("Bid amount must be greater than current price"));

        PlaceBidRequest request = new PlaceBidRequest(new BigDecimal("900.00"));

        mockMvc.perform(post("/api/v1/auctions/10/bids")
                        .with(user(mockPrincipal(2L, "bidder@bidtrax.com")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Bid amount must be greater than current price"));
    }

    @Test
    void placeBid_concurrencyConflict_returns409() throws Exception {
        when(bidService.placeBid(eq(10L), eq(2L), eq(new BigDecimal("1300.00"))))
                .thenThrow(new IllegalStateException("Could not place bid due to high concurrency, try again"));

        PlaceBidRequest request = new PlaceBidRequest(new BigDecimal("1300.00"));

        mockMvc.perform(post("/api/v1/auctions/10/bids")
                        .with(user(mockPrincipal(2L, "bidder@bidtrax.com")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void getBidsForAuction_publicEndpoint_returnsBidHistory() throws Exception {
        BidResponse bid = new BidResponse(
                55L,
                new BigDecimal("1250.00"),
                10L,
                2L,
                "Marko",
                Instant.now()
        );

        when(bidService.getBidsForAuction(10L)).thenReturn(List.of(bid));

        mockMvc.perform(get("/api/v1/auctions/10/bids"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(55))
                .andExpect(jsonPath("$[0].amount").value(1250.00));
    }
}