package com.webapp.bidtrax.auction;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuctionExpirationScheduler {

    private final AuctionRepository auctionRepository;
    private final AuctionClosingService auctionClosingService;
    private final Clock clock;


    @Scheduled(fixedDelayString = "${app.scheduler.auction-close-ms:10000}")
    @SchedulerLock(
            name = "AuctionExpirationScheduler_closeExpiredAuctions",
            lockAtLeastFor = "PT4S",
            lockAtMostFor = "PT30S"
    )
    public void processExpiredAuctions() {
        Instant now=Instant.now(clock);
        List<Auction> expired= auctionRepository.findByStatusAndEndsAtLessThanEqual(AuctionStatus.ACTIVE,now);


        if(expired.isEmpty()){
            return;
        }

        log.debug("Found {} expired auctions to close", expired.size());
        for (Auction auction : expired) {
            auctionClosingService.closeExpiredAuctionSafely(auction.getId());
        }
    }
}
