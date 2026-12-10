package com.webapp.bidtrax.auction;


import com.webapp.bidtrax.bid.Bid;
import com.webapp.bidtrax.bid.BidAttemptService;
import com.webapp.bidtrax.bid.BidRepository;
import com.webapp.bidtrax.realtime.AuctionUpdateEvent;
import com.webapp.bidtrax.user.User;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

@Slf4j
@Service

public class AuctionClosingService {

    private final BidRepository bidRepository;
    private final AuctionRepository auctionRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;


    public AuctionClosingService(BidRepository bidRepository, AuctionRepository auctionRepository, ApplicationEventPublisher eventPublisher, Clock clock) {
        this.bidRepository = bidRepository;
        this.auctionRepository = auctionRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional
    public void closeExpiredAuction(Long auctionId) {
        Auction auction=auctionRepository.findById(auctionId).orElse(null);
        if(auction==null || auction.getStatus() != AuctionStatus.ACTIVE)
        {
            return;
        }

        User winner=bidRepository.findTopByAuctionIdOrderByAmountDescCreatedAtAsc(auctionId)
                .map(Bid::getBidder)
                .orElse(null);

        auction.close(winner);
        auctionRepository.save(auction);

        log.info("Closed auction id={} with winnerId={}",
                auctionId, winner != null ? winner.getId() : "none");


        eventPublisher.publishEvent(new AuctionUpdateEvent(
                "AUCTION_ENDED",
                auction.getId(),
                auction.getStatus(),
                auction.getCurrentPrice(),
                winner != null ? winner.getId() : null,
                winner != null ? winner.getDisplayName() : null,
                winner != null ? winner.getId() : null,
                Instant.now(clock)
        ));
    }

    public void closeExpiredAuctionSafely(Long auctionId) {
        try {
            closeExpiredAuction(auctionId);
        } catch (OptimisticLockingFailureException ex) {
            log.warn("Concurrent update while closing auction id={}, will retry on next tick", auctionId);
        }
    }

}
