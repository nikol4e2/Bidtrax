package com.webapp.bidtrax.realtime;

import com.webapp.bidtrax.auction.dto.AuctionResponse;
import com.webapp.bidtrax.auction.dto.CreateAuctionRequest;
import com.webapp.bidtrax.auth.dto.AuthResponse;
import com.webapp.bidtrax.auth.dto.RegisterRequest;
import com.webapp.bidtrax.bid.dto.PlaceBidRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
public class AuctionWebSocketIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @LocalServerPort
    private int port;


    @Autowired
    private MockMvc mockMvc;


    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void placeBidViaRest_broadcastsEventAfterCommitToStompSubscriber() throws Exception {

        AuthResponse seller = register("ws-seller@bidtrax.com", "Seller");
        CreateAuctionRequest auctionReq = new CreateAuctionRequest(
                "Studio Monitor",
                "Pair of active monitors",
                new BigDecimal("200.00"),
                Instant.now().plus(2, ChronoUnit.HOURS)
        );
        MvcResult auctionRes = mockMvc.perform(post("/api/v1/auctions")
                        .header("Authorization", "Bearer " + seller.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(auctionReq)))
                .andExpect(status().isCreated())
                .andReturn();
        AuctionResponse auction = objectMapper.readValue(
                auctionRes.getResponse().getContentAsString(), AuctionResponse.class);


        WebSocketStompClient stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(new JacksonJsonMessageConverter());

        BlockingQueue<AuctionUpdateEvent> receivedEvents = new LinkedBlockingQueue<>();
        String wsUrl = "ws://localhost:" + port + "/ws";

        StompSession session = stompClient
                .connectAsync(wsUrl, new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS);

        session.subscribe("/topic/auctions/" + auction.id(), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return AuctionUpdateEvent.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                receivedEvents.add((AuctionUpdateEvent) payload);
            }
        });

        Thread.sleep(150);


        AuthResponse bidder = register("ws-bidder@bidtrax.com", "Nikola Bidder");
        mockMvc.perform(post("/api/v1/auctions/" + auction.id() + "/bids")
                        .header("Authorization", "Bearer " + bidder.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlaceBidRequest(new BigDecimal("250.00")))))
                .andExpect(status().isCreated());


        AuctionUpdateEvent event = receivedEvents.poll(5, TimeUnit.SECONDS);
        assertThat(event).isNotNull();
        assertThat(event.eventType()).isEqualTo("BID_PLACED");
        assertThat(event.auctionId()).isEqualTo(auction.id());
        assertThat(event.currentPrice()).isEqualByComparingTo("250.00");
        assertThat(event.highestBidderName()).isEqualTo("Nikola Bidder");

        session.disconnect();
    }

    private AuthResponse register(String email, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(email, name, "StrongPass123!"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readValue(res.getResponse().getContentAsString(), AuthResponse.class);
    }
}
