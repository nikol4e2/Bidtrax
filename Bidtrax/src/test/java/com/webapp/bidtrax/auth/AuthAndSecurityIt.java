package com.webapp.bidtrax.auth;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;
import com.webapp.bidtrax.auction.dto.CreateAuctionRequest;
import com.webapp.bidtrax.auth.dto.AuthResponse;
import com.webapp.bidtrax.auth.dto.LoginRequest;
import com.webapp.bidtrax.auth.dto.RegisterRequest;
import com.webapp.bidtrax.bid.dto.PlaceBidRequest;
import org.springframework.http.MediaType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.stereotype.Service;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
public class AuthAndSecurityIt {


    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres=new PostgreSQLContainer("postgres:16-alpine");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();


    @Test
    void fullJwtFlow_registerCreateAuctionAndBid_succeeds() throws Exception {

        // Register Seller
        RegisterRequest sellerReq = new RegisterRequest("seller@bidtrax.com", "Nikola Seller", "StrongPass123!");
        MvcResult sellerRes = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(sellerReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();


        AuthResponse sellerAuth=objectMapper.readValue(sellerRes.getResponse().getContentAsString(), AuthResponse.class);

        // Create auction with seller jwt

        CreateAuctionRequest auctionReq = new CreateAuctionRequest(
                "Gaming Monitor",
                "27-inch 240Hz IPS",
                new BigDecimal("300.00"),
                Instant.now().plus(3, ChronoUnit.HOURS)
        );

        MvcResult auctionRes= mockMvc.perform(post("/api/v1/auctions")
                .header("Authorization", "Bearer " + sellerAuth.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(auctionReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sellerId").value(sellerAuth.userId()))
                .andReturn();


        Long auctionId = objectMapper.readTree(auctionRes.getResponse().getContentAsString())
                .get("id").asLong();

        //Register bidder and place bid with bidder JWT

        RegisterRequest bidderReq = new RegisterRequest("bidder@bidtrax.com", "Elena Bidder", "StrongPass123!");
        MvcResult bidderRes = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bidderReq)))
                .andExpect(status().isCreated())
                .andReturn();

        AuthResponse bidderAuth = objectMapper.readValue(
                bidderRes.getResponse().getContentAsString(),
                AuthResponse.class
        );

        PlaceBidRequest bidReq = new PlaceBidRequest(new BigDecimal("350.00"));
        mockMvc.perform(post("/api/v1/auctions/" + auctionId + "/bids")
                        .header("Authorization", "Bearer " + bidderAuth.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bidReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bidderId").value(bidderAuth.userId()))
                .andExpect(jsonPath("$.amount").value(350.00));

        // 4. Wrong password on login -> 401 Unauthorized
        LoginRequest badLogin = new LoginRequest("seller@bidtrax.com", "WrongPassword!");
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badLogin)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }
}
