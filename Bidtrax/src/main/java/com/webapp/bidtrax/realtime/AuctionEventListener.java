package com.webapp.bidtrax.realtime;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuctionEventListener {
    private final SimpMessagingTemplate messagingTemplate;


    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAuctionUpdate(AuctionUpdateEvent event) {
        String destination = "/topic/auctions/" + event.auctionId();
        log.debug("Broadcasting {} to {}", event.eventType(), destination);
        messagingTemplate.convertAndSend(destination, event);
    }
}
