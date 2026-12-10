package com.webapp.bidtrax.auction;

import com.webapp.bidtrax.bid.Bid;
import com.webapp.bidtrax.bid.BidRepository;
import com.webapp.bidtrax.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuctionExpirationSchedulerTest {

    @Mock
    private AuctionRepository auctionRepository;

    @Mock
    private BidRepository bidRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private Clock fixedClock;
    private AuctionClosingService closingService;
    private AuctionExpirationScheduler scheduler;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-12-08T16:00:00Z"), ZoneOffset.UTC);
        closingService = new AuctionClosingService(bidRepository,auctionRepository,eventPublisher,fixedClock);
        scheduler = new AuctionExpirationScheduler(auctionRepository, closingService, fixedClock);
    }

    @Test
    void processExpiredAuctions_withBids_setsStatusEndedAndAssignsWinner() {
        User seller = new User("seller@bidtrax.com", "Seller", "pw");
        ReflectionTestUtils.setField(seller, "id", 1L);

        User bidder = new User("winner@bidtrax.com", "Winner", "pw");
        ReflectionTestUtils.setField(bidder, "id", 2L);

        Auction expiredAuction = new Auction(
                "Laptop",
                "ThinkPad",
                new BigDecimal("500.00"),
                Instant.now(fixedClock).minus(1, ChronoUnit.MINUTES),
                seller
        );
        ReflectionTestUtils.setField(expiredAuction, "id", 10L);

        Bid winningBid = new Bid(new BigDecimal("620.00"), expiredAuction, bidder);

        when(auctionRepository.findByStatusAndEndsAtLessThanEqual(AuctionStatus.ACTIVE, Instant.now(fixedClock)))
                .thenReturn(List.of(expiredAuction));
        when(auctionRepository.findById(10L)).thenReturn(Optional.of(expiredAuction));
        when(bidRepository.findTopByAuctionIdOrderByAmountDescCreatedAtAsc(10L))
                .thenReturn(Optional.of(winningBid));

        scheduler.processExpiredAuctions();

        assertThat(expiredAuction.getStatus()).isEqualTo(AuctionStatus.ENDED);
        assertThat(expiredAuction.getWinner()).isEqualTo(bidder);
        verify(auctionRepository).save(expiredAuction);
    }

    @Test
    void processExpiredAuctions_withoutBids_setsStatusEndedWithNullWinner() {
        User seller = new User("seller@bidtrax.com", "Seller", "pw");
        ReflectionTestUtils.setField(seller, "id", 1L);

        Auction expiredAuction = new Auction(
                "Desk",
                "Standing desk",
                new BigDecimal("200.00"),
                Instant.now(fixedClock).minus(5, ChronoUnit.MINUTES),
                seller
        );
        ReflectionTestUtils.setField(expiredAuction, "id", 11L);

        when(auctionRepository.findByStatusAndEndsAtLessThanEqual(AuctionStatus.ACTIVE, Instant.now(fixedClock)))
                .thenReturn(List.of(expiredAuction));
        when(auctionRepository.findById(11L)).thenReturn(Optional.of(expiredAuction));
        when(bidRepository.findTopByAuctionIdOrderByAmountDescCreatedAtAsc(11L))
                .thenReturn(Optional.empty());

        scheduler.processExpiredAuctions();

        assertThat(expiredAuction.getStatus()).isEqualTo(AuctionStatus.ENDED);
        assertThat(expiredAuction.getWinner()).isNull();
        verify(auctionRepository).save(expiredAuction);
    }
}