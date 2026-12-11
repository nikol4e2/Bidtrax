package com.webapp.bidtrax.realtime;


import com.webapp.bidtrax.auction.dto.AuctionBroadcastMessage;
import com.webapp.bidtrax.common.config.RedisPubSubConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuctionEventListener {
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;


    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAuctionUpdate(AuctionUpdateEvent event) {
        String destination = "/topic/auctions/" + event.auctionId();
        log.debug("Broadcasting {} to {}", event.eventType(), destination);
        try {
            String envelope = objectMapper.writeValueAsString(
                    new AuctionBroadcastMessage(destination, event)
            );
            redisTemplate.convertAndSend(RedisPubSubConfig.AUCTION_EVENTS_CHANNEL, envelope);
        } catch (Exception e) {
            log.error("Failed to publish {} to Redis channel for {}", event.eventType(), destination, e);
        }
    }
}
