package com.webapp.bidtrax.common.config;

import com.webapp.bidtrax.auction.dto.AuctionBroadcastMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class RedisPubSubConfig {

    public static final String AUCTION_EVENTS_CHANNEL = "bidtrax:auction-events";
    private static final Logger log = LoggerFactory.getLogger(RedisPubSubConfig.class);


    @Bean
    public ChannelTopic auctionEventsTopic() {
        return new ChannelTopic(AUCTION_EVENTS_CHANNEL);
    }

    @Bean
    public MessageListener redisAuctionMessageListener(
            SimpMessagingTemplate messagingTemplate,
            ObjectMapper objectMapper
    ) {
        return (message, pattern) -> {
            try {
                AuctionBroadcastMessage broadcast =
                        objectMapper.readValue(message.getBody(), AuctionBroadcastMessage.class);
                messagingTemplate.convertAndSend(broadcast.destination(), broadcast.payload());
            } catch (Exception e) {
                log.error("Failed to relay Redis pub/sub event to WebSocket", e);
            }
        };
    }

    @Bean
    public RedisMessageListenerContainer redisMessageListenerContainer(
            RedisConnectionFactory connectionFactory,
            MessageListener redisAuctionMessageListener,
            ChannelTopic auctionEventsTopic
    ) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(redisAuctionMessageListener, auctionEventsTopic);
        return container;
    }



}
