package com.webapp.bidtrax.auction;


import com.webapp.bidtrax.bid.Bid;
import com.webapp.bidtrax.bid.BidRepository;
import com.webapp.bidtrax.user.User;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

@Slf4j
@Service

public class AuctionClosingService {

    private final BidRepository bidRepository;
    private final AuctionRepository auctionRepository;


    public AuctionClosingService(BidRepository bidRepository, AuctionRepository auctionRepository) {
        this.bidRepository = bidRepository;
        this.auctionRepository = auctionRepository;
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
    }

    public void closeExpiredAuctionSafely(Long auctionId) {
        try {
            closeExpiredAuction(auctionId);
        } catch (OptimisticLockingFailureException ex) {
            log.warn("Concurrent update while closing auction id={}, will retry on next tick", auctionId);
        }
    }

}
